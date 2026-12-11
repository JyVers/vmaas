package org.acme.rbac.port;

import org.acme.rbac.domain.EnvironmentToken;

public interface EnvironmentTokenIssuer {
    EnvironmentToken issueToken(String namespace);
}
