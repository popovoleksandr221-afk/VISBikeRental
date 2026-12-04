package org.example.connection;

import org.example.dao.*;
import org.example.models.Database;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.function.Supplier;

public class SQLConnection implements IDataConnection, AutoCloseable {

    private final Connection connection;
    private final IdentityMap identityMap = new IdentityMap();

    public SQLConnection(AppConfig config) throws SQLException {
        this(Database.getConnection(config));
    }

    SQLConnection(Connection connection) {
        this.connection = Objects.requireNonNull(connection);
    }

    @Override
    public ICategoryDao createCategoryDao() {
        return new CategorySQLDao(connection, identityMap);
    }
    @Override
    public IEquipmentDao createEquipmentDao() {
        return new EquipmentSQLDao(connection, identityMap);
    }

    @Override
    public IUserDao createUserDao() {
        return new UserSQLDao(connection, identityMap);
    }

    @Override
    public IBookingDao createBookingDao() {
        return new BookingSQLDao(connection, identityMap);
    }

    /** Call before a new unit of work when data may have changed outside this connection. */
    public void clearIdentityMap() {
        identityMap.clear();
    }

    public <T> T inTransaction(Supplier<T> work) {
        try {
            if (!connection.getAutoCommit()) {
                throw new IllegalStateException("Transakce již probíhá.");
            }
            connection.setAutoCommit(false);
            identityMap.clear();
            try {
                T result = work.get();
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException | Error e) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }
                if (e instanceof SQLException sql) {
                    throw new IllegalStateException("Transakci se nepodařilo potvrdit.", sql);
                }
                throw e;
            } finally {
                identityMap.clear();
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Chyba transakce.", e);
        }
    }

    @Override
    public void close() throws SQLException {
        identityMap.clear();
        connection.close();
    }
}
