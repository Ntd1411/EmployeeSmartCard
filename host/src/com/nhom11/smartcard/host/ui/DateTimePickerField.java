package com.nhom11.smartcard.host.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ActionListener;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;

/**
 * Reusable date / date-time text input with an inline calendar icon button that opens
 * a month-grid calendar popup (plus HH:mm:ss time spinners in DATE_TIME mode).
 */
final class DateTimePickerField extends JPanel {

    enum Mode {
        DATE,
        DATE_TIME
    }

    private final Mode mode;
    private final JTextField textField;
    private final JButton calendarBtn;
    private Runnable onValuePicked;

    DateTimePickerField(Mode mode, int columns) {
        super(new BorderLayout(0, 0));
        this.mode = mode;
        setOpaque(false);

        this.textField = new JTextField(columns);
        UiTheme.styleField(textField, Math.max(95, columns * 9));

        this.calendarBtn = new JButton(UiTheme.createCalendarIcon(UiTheme.PRIMARY));
        calendarBtn.setToolTipText(mode == Mode.DATE_TIME ? "Chọn ngày & giờ trên lịch" : "Chọn ngày trên lịch");
        calendarBtn.setMargin(new Insets(4, 8, 4, 8));
        calendarBtn.setPreferredSize(new Dimension(34, 34));
        UiTheme.styleIconToolButton(calendarBtn);
        calendarBtn.addActionListener(e -> openPopup());

        add(textField, BorderLayout.CENTER);
        add(calendarBtn, BorderLayout.EAST);
    }

    String getText() {
        return textField.getText();
    }

    void setText(String text) {
        textField.setText(text == null ? "" : text);
    }

    JTextField getTextField() {
        return textField;
    }

    void setOnValuePicked(Runnable onValuePicked) {
        this.onValuePicked = onValuePicked;
    }

    void addActionListener(ActionListener listener) {
        textField.addActionListener(listener);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        textField.setEnabled(enabled);
        calendarBtn.setEnabled(enabled);
    }

    void setEditable(boolean editable) {
        textField.setEditable(editable);
        calendarBtn.setEnabled(editable && isEnabled());
    }

    private void openPopup() {
        if (!calendarBtn.isEnabled()) {
            return;
        }
        LocalDate initialDate = LocalDate.now();
        LocalTime initialTime = LocalTime.now().truncatedTo(ChronoUnit.SECONDS);
        String raw = textField.getText().trim();
        if (!raw.isEmpty()) {
            try {
                if (mode == Mode.DATE) {
                    initialDate = UiTheme.parseDate(raw);
                } else {
                    LocalDateTime dt = UiTheme.parseDateTime(raw);
                    initialDate = dt.toLocalDate();
                    initialTime = dt.toLocalTime().truncatedTo(ChronoUnit.SECONDS);
                }
            } catch (IllegalArgumentException ignored) {
                // keep now as fallback
            }
        }

        JPopupMenu popup = new JPopupMenu();
        popup.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.CARD_BORDER, 1),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        popup.setBackground(UiTheme.CARD_BG);

        final YearMonth[] shownMonth = { YearMonth.from(initialDate) };
        final LocalDate[] selectedDate = { initialDate };

        JPanel root = new JPanel(new BorderLayout(0, 8));
        root.setBackground(UiTheme.CARD_BG);

        // Header: << < Thang MM/YYYY > >>
        JPanel header = new JPanel(new BorderLayout(4, 0));
        header.setOpaque(false);
        JPanel leftNav = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));
        leftNav.setOpaque(false);
        JButton prevYear = navBtn("«");
        JButton prevMonth = navBtn("‹");
        leftNav.add(prevYear);
        leftNav.add(prevMonth);

        JLabel monthLabel = new JLabel("", SwingConstants.CENTER);
        monthLabel.setFont(monthLabel.getFont().deriveFont(Font.BOLD, 13f));
        monthLabel.setForeground(UiTheme.TEXT_PRIMARY);

        JPanel rightNav = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 0));
        rightNav.setOpaque(false);
        JButton nextMonth = navBtn("›");
        JButton nextYear = navBtn("»");
        rightNav.add(nextMonth);
        rightNav.add(nextYear);

        header.add(leftNav, BorderLayout.WEST);
        header.add(monthLabel, BorderLayout.CENTER);
        header.add(rightNav, BorderLayout.EAST);
        root.add(header, BorderLayout.NORTH);

        // Calendar grid
        JPanel gridHolder = new JPanel(new BorderLayout(0, 4));
        gridHolder.setOpaque(false);

        JPanel weekdays = new JPanel(new GridLayout(1, 7, 2, 2));
        weekdays.setOpaque(false);
        for (String wd : new String[] { "T2", "T3", "T4", "T5", "T6", "T7", "CN" }) {
            JLabel l = new JLabel(wd, SwingConstants.CENTER);
            l.setFont(l.getFont().deriveFont(Font.BOLD, 11f));
            l.setForeground(UiTheme.TEXT_SECONDARY);
            weekdays.add(l);
        }
        gridHolder.add(weekdays, BorderLayout.NORTH);

        JPanel daysGrid = new JPanel(new GridLayout(6, 7, 2, 2));
        daysGrid.setOpaque(false);
        gridHolder.add(daysGrid, BorderLayout.CENTER);
        root.add(gridHolder, BorderLayout.CENTER);

        // Optional time row & footer buttons
        JSpinner hourSpin = new JSpinner(new SpinnerNumberModel(initialTime.getHour(), 0, 23, 1));
        JSpinner minSpin = new JSpinner(new SpinnerNumberModel(initialTime.getMinute(), 0, 59, 1));
        JSpinner secSpin = new JSpinner(new SpinnerNumberModel(initialTime.getSecond(), 0, 59, 1));
        hourSpin.setEditor(new JSpinner.NumberEditor(hourSpin, "00"));
        minSpin.setEditor(new JSpinner.NumberEditor(minSpin, "00"));
        secSpin.setEditor(new JSpinner.NumberEditor(secSpin, "00"));

        Runnable applySelection = () -> {
            if (mode == Mode.DATE) {
                textField.setText(selectedDate[0].format(UiTheme.DATE_FMT));
            } else {
                LocalTime t = LocalTime.of(
                        ((Number) hourSpin.getValue()).intValue(),
                        ((Number) minSpin.getValue()).intValue(),
                        ((Number) secSpin.getValue()).intValue());
                textField.setText(LocalDateTime.of(selectedDate[0], t).format(UiTheme.DATE_TIME_FMT));
            }
            popup.setVisible(false);
            if (onValuePicked != null) {
                onValuePicked.run();
            }
        };

        Runnable[] rebuildDays = new Runnable[1];
        rebuildDays[0] = () -> {
            YearMonth ym = shownMonth[0];
            monthLabel.setText(String.format("Tháng %02d / %d", ym.getMonthValue(), ym.getYear()));
            daysGrid.removeAll();
            LocalDate first = ym.atDay(1);
            int offset = first.getDayOfWeek().getValue() - 1; // Monday = 0
            int daysInMonth = ym.lengthOfMonth();
            LocalDate today = LocalDate.now();
            for (int i = 0; i < 42; i++) {
                int dayNum = i - offset + 1;
                if (dayNum < 1 || dayNum > daysInMonth) {
                    daysGrid.add(new JLabel(""));
                } else {
                    LocalDate cellDate = ym.atDay(dayNum);
                    JButton dayBtn = new JButton(String.valueOf(dayNum));
                    dayBtn.setFocusPainted(false);
                    dayBtn.setMargin(new Insets(2, 4, 2, 4));
                    dayBtn.setPreferredSize(new Dimension(32, 26));
                    dayBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                    if (cellDate.equals(selectedDate[0])) {
                        dayBtn.putClientProperty("FlatLaf.style",
                                "background: #2563EB; foreground: #FFFFFF; borderWidth: 0; font: bold");
                        dayBtn.setBackground(UiTheme.PRIMARY);
                        dayBtn.setForeground(Color.WHITE);
                    } else if (cellDate.equals(today)) {
                        dayBtn.putClientProperty("FlatLaf.style", UiTheme.isDarkMode()
                                ? "background: #1E3A8A; foreground: #DBEAFE; borderColor: #60A5FA; font: bold"
                                : "background: #EFF6FF; foreground: #1D4ED8; borderColor: #93C5FD; font: bold");
                    } else {
                        dayBtn.putClientProperty("FlatLaf.style", UiTheme.isDarkMode()
                                ? "background: #1E293B; foreground: #F1F5F9; borderWidth: 0; hoverBackground: #334155"
                                : "background: #FFFFFF; foreground: #0F172A; borderWidth: 0; hoverBackground: #F1F5F9");
                    }
                    dayBtn.addActionListener(ev -> {
                        selectedDate[0] = cellDate;
                        if (mode == Mode.DATE) {
                            applySelection.run();
                        } else {
                            rebuildDays[0].run();
                        }
                    });
                    daysGrid.add(dayBtn);
                }
            }
            daysGrid.revalidate();
            daysGrid.repaint();
        };

        prevYear.addActionListener(e -> { shownMonth[0] = shownMonth[0].minusYears(1); rebuildDays[0].run(); });
        prevMonth.addActionListener(e -> { shownMonth[0] = shownMonth[0].minusMonths(1); rebuildDays[0].run(); });
        nextMonth.addActionListener(e -> { shownMonth[0] = shownMonth[0].plusMonths(1); rebuildDays[0].run(); });
        nextYear.addActionListener(e -> { shownMonth[0] = shownMonth[0].plusYears(1); rebuildDays[0].run(); });
        rebuildDays[0].run();

        JPanel south = new JPanel(new BorderLayout(0, 6));
        south.setOpaque(false);
        if (mode == Mode.DATE_TIME) {
            JPanel timeRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0));
            timeRow.setOpaque(false);
            JLabel lbl = new JLabel("Giờ:");
            lbl.setForeground(UiTheme.TEXT_SECONDARY);
            timeRow.add(lbl);
            timeRow.add(hourSpin);
            timeRow.add(new JLabel(":"));
            timeRow.add(minSpin);
            timeRow.add(new JLabel(":"));
            timeRow.add(secSpin);
            south.add(timeRow, BorderLayout.NORTH);
        }

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.setOpaque(false);
        JButton nowBtn = new JButton(mode == Mode.DATE ? "Hôm nay" : "Bây giờ");
        UiTheme.styleSecondaryButton(nowBtn);
        nowBtn.addActionListener(e -> {
            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
            selectedDate[0] = now.toLocalDate();
            shownMonth[0] = YearMonth.from(selectedDate[0]);
            hourSpin.setValue(now.getHour());
            minSpin.setValue(now.getMinute());
            secSpin.setValue(now.getSecond());
            applySelection.run();
        });
        actions.add(nowBtn);
        if (mode == Mode.DATE_TIME) {
            JButton okBtn = new JButton("Áp dụng");
            UiTheme.stylePrimaryButton(okBtn);
            okBtn.addActionListener(e -> applySelection.run());
            actions.add(okBtn);
        }
        south.add(actions, BorderLayout.SOUTH);
        root.add(south, BorderLayout.SOUTH);

        popup.add(root);
        popup.show(calendarBtn, Math.min(0, calendarBtn.getWidth() - 260), calendarBtn.getHeight() + 2);
    }

    private static JButton navBtn(String text) {
        JButton btn = new JButton(text);
        btn.setFocusPainted(false);
        btn.setMargin(new Insets(2, 6, 2, 6));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.putClientProperty("FlatLaf.style", UiTheme.isDarkMode()
                ? "background: #334155; foreground: #F1F5F9; borderColor: #475569; hoverBackground: #475569"
                : "background: #F8FAFC; foreground: #334155; borderColor: #E2E8F0; hoverBackground: #E2E8F0");
        return btn;
    }
}
