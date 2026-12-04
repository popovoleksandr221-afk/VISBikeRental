package org.example.factory;

import org.example.connection.AppConfig;
import org.example.connection.SQLConnection;
import org.example.connection.TextConnection;

import java.sql.SQLException;

public class DataConnectionFactory {

    public static SQLConnection createSql(AppConfig config) throws SQLException {
        return new SQLConnection(config);
    }

    public static TextConnection createText(AppConfig config) {
        return new TextConnection(config);
    }

}
