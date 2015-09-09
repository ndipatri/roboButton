package com.ndipatri.roboButton.dagger.daos;

import android.content.Context;
import android.util.Log;

import com.j256.ormlite.android.apptools.OpenHelperManager;
import com.j256.ormlite.dao.RuntimeExceptionDao;
import com.j256.ormlite.stmt.PreparedQuery;
import com.j256.ormlite.stmt.QueryBuilder;
import com.j256.ormlite.stmt.UpdateBuilder;
import com.j256.ormlite.stmt.Where;
import com.ndipatri.roboButton.RBApplication;
import com.ndipatri.roboButton.database.OrmLiteDatabaseHelper;
import com.ndipatri.roboButton.enums.ButtonState;
import com.ndipatri.roboButton.models.Button;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.utils.BusProvider;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;

import javax.inject.Inject;

public class BeaconDao {

    private static final String TAG = BeaconDao.class.getCanonicalName();

    @Inject BusProvider bus;

    private RuntimeExceptionDao<EddystoneBeacon, String> beaconDao;

    public BeaconDao(final OrmLiteDatabaseHelper ormLiteDatabaseHelper) {
        RBApplication.getInstance().getGraph().inject(this);

        beaconDao = ormLiteDatabaseHelper.getBeaconDao();

        bus.register(this);
    }

    public void createOrUpdateBeacon(final EddystoneBeacon dirtyBeacon) {
        beaconDao.createOrUpdate(dirtyBeacon);
    }

    public List<EddystoneBeacon> getBeacons() {

        List<EddystoneBeacon> beacons;

        QueryBuilder<EddystoneBeacon, String> queryBuilder = beaconDao.queryBuilder();
        try {
            PreparedQuery<EddystoneBeacon> preparedQuery = queryBuilder.prepare();
            beacons = beaconDao.query(preparedQuery);
        } catch (SQLException s) {
            Log.e(TAG, "Exception while retrieving beacons.", s);
            beacons = null;
        }

        return beacons;
    }

    public EddystoneBeacon getBeacon(String hardwareAddress) {
        QueryBuilder<EddystoneBeacon, String> queryBuilder = beaconDao.queryBuilder();
        try {
            Where<EddystoneBeacon, String> where = queryBuilder.where();
            where.eq(EddystoneBeacon.HARDWARE_ADDRESS_COLUMN_NAME, hardwareAddress);
            return beaconDao.queryForFirst(queryBuilder.prepare());
        } catch (SQLException e) {
            Log.e(beaconDao.getDataClass().getName(), "Exception while retrieving object.", e);
            throw new RuntimeException(e);
        }
    }

    public void deleteAll() {
        try {
            beaconDao.deleteBuilder().delete();
        } catch (SQLException s) {
            Log.e(TAG, "Exception while deleting beacons.", s);
        }
    }

    public void delete(EddystoneBeacon beacon) {
        if (beacon == null) {
            return;
        }
        beaconDao.delete(beacon);
    }
}
