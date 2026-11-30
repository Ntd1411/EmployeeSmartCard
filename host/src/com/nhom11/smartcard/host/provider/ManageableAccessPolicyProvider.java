package com.nhom11.smartcard.host.provider;

import com.nhom11.smartcard.host.model.AccessRule;
import com.nhom11.smartcard.host.model.TemporaryGrant;
import java.io.IOException;
import java.util.List;

/**
 * Administrative extension of {@link AccessPolicyProvider} for managing US01 rules and US02 temporary grants.
 */
public interface ManageableAccessPolicyProvider extends AccessPolicyProvider {

    List<AccessRule> listRules();

    List<TemporaryGrant> listGrants();

    void saveRule(AccessRule rule) throws IOException;

    void saveGrant(TemporaryGrant grant) throws IOException;
}
