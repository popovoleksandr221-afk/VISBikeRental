package org.example.connection;

import org.example.dao.CredentialTextDao;

public class TextConnection {

    private final CredentialTextDao credentialDao;

    public TextConnection(AppConfig config) {
        this.credentialDao = new CredentialTextDao(config.credentialsPath(), config.adminToken());
    }

    public CredentialTextDao createCredentialDao() {
        return credentialDao;
    }

}
