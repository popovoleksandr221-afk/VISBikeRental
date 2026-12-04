package org.example.connection;

import org.example.dao.ICategoryDao;
import org.example.dao.IBookingDao;
import org.example.dao.IEquipmentDao;
import org.example.dao.IUserDao;

public interface IDataConnection {

    IEquipmentDao createEquipmentDao();

    IUserDao createUserDao();

    ICategoryDao createCategoryDao();

    IBookingDao createBookingDao();
}
