package com.nhom11.smartcard.host.ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Dual-mode selector component:
 * <ul>
 *   <li>Admin mode ({@code searchable = true}): editable search input with a 5-row scrollable
 *       dropdown card using hybrid search (prefix binary search on sorted key + diacritic-insensitive
 *       substring match on full display text). Empty query displays the full scrollable list.</li>
 *   <li>User mode ({@code searchable = false}): standard {@link JComboBox} unchanged.</li>
 * </ul>
 */
public final class SearchableSelector<T> extends JPanel {

    private static final String CARD_SEARCH = "SEARCH";
    private static final String CARD_COMBO = "COMBO";
    private static final int MAX_VISIBLE_ROWS = 5;
    private static final int ROW_HEIGHT = 30;

    private final Function<T, String> keyExtractor;
    private final Function<T, String> labelExtractor;

    private final CardLayout cardLayout = new CardLayout();
    private final JComboBox<T> standardCombo = new JComboBox<>();
    private final JTextField searchField = new JTextField();
    private final JButton dropBtn = new JButton(UiTheme.createChevronDownIcon(UiTheme.TEXT_SECONDARY));
    private final JPopupMenu popup = new JPopupMenu();
    private final DefaultListModel<T> listModel = new DefaultListModel<>();
    private final JList<T> resultList = new JList<>(listModel);
    private final JScrollPane listScroll = new JScrollPane(resultList);

    private final List<T> allItems = new ArrayList<>();
    private final List<IndexedItem<T>> sortedByKey = new ArrayList<>();
    private final List<Runnable> selectionListeners = new ArrayList<>();

    private T selectedItem;
    private boolean searchable = true;
    private boolean suppressingEvents = false;
    private boolean updatingText = false;

    public SearchableSelector(Function<T, String> keyExtractor, Function<T, String> labelExtractor, int preferredWidth) {
        this.keyExtractor = Objects.requireNonNull(keyExtractor, "keyExtractor");
        this.labelExtractor = Objects.requireNonNull(labelExtractor, "labelExtractor");

        setLayout(cardLayout);
        setOpaque(false);

        int width = Math.max(180, preferredWidth);
        UiTheme.styleField(standardCombo, width);
        standardCombo.addActionListener(e -> {
            if (suppressingEvents || searchable) {
                return;
            }
            @SuppressWarnings("unchecked")
            T chosen = (T) standardCombo.getSelectedItem();
            if (!Objects.equals(chosen, selectedItem)) {
                selectedItem = chosen;
                syncTextFromSelection();
                fireSelectionChanged();
            }
        });

        JPanel searchPanel = new JPanel(new BorderLayout(0, 0));
        searchPanel.setOpaque(false);
        UiTheme.styleField(searchField, Math.max(150, width - 30));
        searchField.putClientProperty("JTextField.placeholderText", "Tìm theo mã hoặc tên...");

        dropBtn.setMargin(new Insets(2, 6, 2, 6));
        dropBtn.setPreferredSize(new Dimension(30, 34));
        UiTheme.styleIconToolButton(dropBtn);
        dropBtn.addActionListener(e -> {
            if (!searchField.isEnabled()) {
                return;
            }
            if (popup.isVisible()) {
                popup.setVisible(false);
            } else {
                searchField.requestFocusInWindow();
                searchField.selectAll();
                showFilteredPopup("");
            }
        });

        searchPanel.add(searchField, BorderLayout.CENTER);
        searchPanel.add(dropBtn, BorderLayout.EAST);

        configurePopup();
        configureSearchFieldListeners();

        add(searchPanel, CARD_SEARCH);
        add(standardCombo, CARD_COMBO);
        cardLayout.show(this, CARD_SEARCH);
    }

    private void configurePopup() {
        popup.setFocusable(false);
        popup.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.CARD_BORDER, 1),
                BorderFactory.createEmptyBorder(4, 4, 4, 4)));
        popup.setBackground(UiTheme.CARD_BG);

        resultList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        resultList.setFixedCellHeight(ROW_HEIGHT);
        resultList.setBackground(UiTheme.CARD_BG);
        resultList.setSelectionBackground(new Color(239, 246, 255));
        resultList.setSelectionForeground(UiTheme.PRIMARY);
        resultList.setFocusable(false);
        resultList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(
                    JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                JLabel lbl = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, false);
                @SuppressWarnings("unchecked")
                T item = (T) value;
                lbl.setText(item == null ? "" : labelExtractor.apply(item));
                lbl.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
                if (isSelected) {
                    lbl.setBackground(UiTheme.isDarkMode() ? new Color(30, 58, 138) : new Color(239, 246, 255));
                    lbl.setForeground(UiTheme.isDarkMode() ? Color.WHITE : UiTheme.PRIMARY);
                } else {
                    lbl.setBackground(UiTheme.CARD_BG);
                    lbl.setForeground(UiTheme.TEXT_PRIMARY);
                }
                return lbl;
            }
        });

        resultList.addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int idx = resultList.locationToIndex(e.getPoint());
                if (idx >= 0 && idx != resultList.getSelectedIndex()) {
                    resultList.setSelectedIndex(idx);
                }
            }
        });
        resultList.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                int idx = resultList.locationToIndex(e.getPoint());
                if (idx >= 0 && idx < listModel.size()) {
                    chooseItem(listModel.get(idx));
                }
            }
        });

        listScroll.setBorder(BorderFactory.createEmptyBorder());
        listScroll.getVerticalScrollBar().setUnitIncrement(ROW_HEIGHT);
        popup.add(listScroll);
    }

    private void configureSearchFieldListeners() {
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) { onQueryChanged(); }
            @Override
            public void removeUpdate(DocumentEvent e) { onQueryChanged(); }
            @Override
            public void changedUpdate(DocumentEvent e) { onQueryChanged(); }
        });

        searchField.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (searchField.isEnabled() && searchable) {
                    SwingUtilities.invokeLater(() -> {
                        if (searchField.isShowing()) {
                            String txt = searchField.getText();
                            if (selectedItem != null && txt.equals(labelExtractor.apply(selectedItem))) {
                                searchField.selectAll();
                                showFilteredPopup("");
                            } else {
                                showFilteredPopup(txt);
                            }
                        }
                    });
                }
            }
        });

        searchField.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (!searchable) {
                    return;
                }
                if (e.getKeyCode() == KeyEvent.VK_DOWN) {
                    if (!popup.isVisible()) {
                        showFilteredPopup(searchField.getText());
                    } else if (!listModel.isEmpty()) {
                        int next = Math.min(listModel.size() - 1, resultList.getSelectedIndex() + 1);
                        resultList.setSelectedIndex(next);
                        resultList.ensureIndexIsVisible(next);
                    }
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_UP) {
                    if (popup.isVisible() && !listModel.isEmpty()) {
                        int prev = Math.max(0, resultList.getSelectedIndex() - 1);
                        resultList.setSelectedIndex(prev);
                        resultList.ensureIndexIsVisible(prev);
                    }
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    if (popup.isVisible() && !listModel.isEmpty()) {
                        int idx = Math.max(0, resultList.getSelectedIndex());
                        chooseItem(listModel.get(idx));
                        e.consume();
                    }
                } else if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    popup.setVisible(false);
                    syncTextFromSelection();
                    e.consume();
                }
            }
        });

        searchField.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                SwingUtilities.invokeLater(() -> {
                    if (!searchField.isFocusOwner()) {
                        popup.setVisible(false);
                        syncTextFromSelection();
                    }
                });
            }
        });
    }

    private void onQueryChanged() {
        if (updatingText || !searchable || !searchField.isShowing()) {
            return;
        }
        showFilteredPopup(searchField.getText());
    }

    private void showFilteredPopup(String query) {
        if (!searchField.isShowing() || !searchField.isEnabled()) {
            return;
        }
        List<T> matches = filterHybrid(allItems, sortedByKey, query);
        listModel.clear();
        for (T item : matches) {
            listModel.addElement(item);
        }
        if (matches.isEmpty()) {
            popup.setVisible(false);
            return;
        }
        int visible = Math.min(MAX_VISIBLE_ROWS, matches.size());
        int popupWidth = Math.max(getWidth(), 260);
        popup.setBackground(UiTheme.CARD_BG);
        popup.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.CARD_BORDER, 1),
                BorderFactory.createEmptyBorder(4, 4, 4, 4)));
        resultList.setBackground(UiTheme.CARD_BG);
        listScroll.getViewport().setBackground(UiTheme.CARD_BG);
        listScroll.setPreferredSize(new Dimension(popupWidth - 10, visible * ROW_HEIGHT + 4));
        resultList.setVisibleRowCount(visible);
        int selectedIdx = selectedItem == null ? 0 : Math.max(0, matches.indexOf(selectedItem));
        resultList.setSelectedIndex(selectedIdx);
        resultList.ensureIndexIsVisible(selectedIdx);
        popup.pack();
        popup.show(this, 0, getHeight() + 2);
        searchField.requestFocusInWindow();
    }

    private void chooseItem(T item) {
        boolean changed = !Objects.equals(item, selectedItem);
        selectedItem = item;
        suppressingEvents = true;
        try {
            standardCombo.setSelectedItem(item);
            syncTextFromSelection();
        } finally {
            suppressingEvents = false;
        }
        popup.setVisible(false);
        if (changed) {
            fireSelectionChanged();
        }
    }

    private void syncTextFromSelection() {
        updatingText = true;
        try {
            searchField.setText(selectedItem == null ? "" : labelExtractor.apply(selectedItem));
            searchField.setCaretPosition(0);
        } finally {
            updatingText = false;
        }
    }

    private void fireSelectionChanged() {
        for (Runnable r : selectionListeners) {
            r.run();
        }
    }

    public void setSearchable(boolean searchable) {
        if (this.searchable == searchable) {
            return;
        }
        this.searchable = searchable;
        popup.setVisible(false);
        cardLayout.show(this, searchable ? CARD_SEARCH : CARD_COMBO);
        revalidate();
        repaint();
    }

    public boolean isSearchable() {
        return searchable;
    }

    public void addSelectionListener(Runnable listener) {
        selectionListeners.add(Objects.requireNonNull(listener, "listener"));
    }

    public void setItems(List<T> items) {
        suppressingEvents = true;
        try {
            allItems.clear();
            sortedByKey.clear();
            DefaultComboBoxModel<T> comboModel = new DefaultComboBoxModel<>();
            if (items != null) {
                for (T item : items) {
                    if (item == null) {
                        continue;
                    }
                    allItems.add(item);
                    comboModel.addElement(item);
                    sortedByKey.add(new IndexedItem<>(
                            item,
                            normalize(keyExtractor.apply(item)),
                            normalize(labelExtractor.apply(item))));
                }
            }
            sortedByKey.sort(Comparator.comparing(IndexedItem::normalizedKey));
            standardCombo.setModel(comboModel);
            if (selectedItem != null && allItems.contains(selectedItem)) {
                standardCombo.setSelectedItem(selectedItem);
            } else if (!allItems.isEmpty()) {
                selectedItem = allItems.get(0);
                standardCombo.setSelectedIndex(0);
            } else {
                selectedItem = null;
            }
            syncTextFromSelection();
        } finally {
            suppressingEvents = false;
        }
    }

    public T getSelectedItem() {
        return selectedItem;
    }

    public void setSelectedItem(T item) {
        suppressingEvents = true;
        try {
            if (item != null && allItems.contains(item)) {
                selectedItem = item;
                standardCombo.setSelectedItem(item);
            } else if (!allItems.isEmpty()) {
                selectedItem = allItems.get(0);
                standardCombo.setSelectedIndex(0);
            } else {
                selectedItem = null;
            }
            syncTextFromSelection();
        } finally {
            suppressingEvents = false;
        }
    }

    public boolean selectByPredicate(Predicate<T> predicate) {
        for (T item : allItems) {
            if (predicate.test(item)) {
                setSelectedItem(item);
                return true;
            }
        }
        return false;
    }

    public int getItemCount() {
        return allItems.size();
    }

    public T getItemAt(int index) {
        return allItems.get(index);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        standardCombo.setEnabled(enabled);
        searchField.setEnabled(enabled);
        dropBtn.setEnabled(enabled);
        if (!enabled) {
            popup.setVisible(false);
        }
    }

    /**
     * Public helper for unit testing and reuse: runs prefix binary search on normalized keys
     * sorted ascending, then appends diacritic-insensitive substring matches on full labels.
     */
    public static <T> List<T> filterHybrid(
            List<T> items,
            Function<T, String> keyExtractor,
            Function<T, String> labelExtractor,
            String query) {
        List<IndexedItem<T>> indexed = new ArrayList<>(items.size());
        for (T item : items) {
            indexed.add(new IndexedItem<>(
                    item,
                    normalize(keyExtractor.apply(item)),
                    normalize(labelExtractor.apply(item))));
        }
        indexed.sort(Comparator.comparing(IndexedItem::normalizedKey));
        return filterHybrid(items, indexed, query);
    }

    private static <T> List<T> filterHybrid(
            List<T> allItems,
            List<IndexedItem<T>> sortedByKey,
            String rawQuery) {
        String q = normalize(rawQuery);
        if (q.isEmpty()) {
            return new ArrayList<>(allItems);
        }

        List<T> result = new ArrayList<>();
        IdentityHashMap<T, Boolean> seen = new IdentityHashMap<>();

        // 1. Binary search lower bound for prefix match on sorted keys (O(log N + K))
        int lo = 0;
        int hi = sortedByKey.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (sortedByKey.get(mid).normalizedKey().compareTo(q) < 0) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        for (int i = lo; i < sortedByKey.size(); i++) {
            IndexedItem<T> entry = sortedByKey.get(i);
            if (!entry.normalizedKey().startsWith(q)) {
                break;
            }
            if (seen.put(entry.item(), Boolean.TRUE) == null) {
                result.add(entry.item());
            }
        }

        // 2. Diacritic-insensitive substring match on full display text
        for (IndexedItem<T> entry : sortedByKey) {
            if (!seen.containsKey(entry.item()) && entry.normalizedLabel().contains(q)) {
                seen.put(entry.item(), Boolean.TRUE);
                result.add(entry.item());
            }
        }
        return result;
    }

    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String trimmed = text.trim().toLowerCase(Locale.ROOT)
                .replace('đ', 'd');
        String decomposed = Normalizer.normalize(trimmed, Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(decomposed.length());
        for (int i = 0; i < decomposed.length(); i++) {
            char c = decomposed.charAt(i);
            if (Character.getType(c) != Character.NON_SPACING_MARK) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private record IndexedItem<T>(T item, String normalizedKey, String normalizedLabel) {
    }
}
