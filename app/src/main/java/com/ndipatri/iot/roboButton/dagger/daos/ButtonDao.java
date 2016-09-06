package com.ndipatri.iot.roboButton.dagger.daos;

import com.google.common.base.Optional;
import com.j256.ormlite.dao.RuntimeExceptionDao;
import com.j256.ormlite.stmt.PreparedQuery;
import com.j256.ormlite.stmt.QueryBuilder;
import com.j256.ormlite.stmt.UpdateBuilder;
import com.j256.ormlite.stmt.Where;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.database.OrmLiteDatabaseHelper;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.events.ButtonUpdatedEvent;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;

import javax.inject.Inject;

public class ButtonDao {

    private static RoboLogger Log = new RoboLogger(ButtonDao.class);

    @Inject BusProvider bus;

    private RuntimeExceptionDao<Button, Long> buttonDao;

    public ButtonDao(final OrmLiteDatabaseHelper ormLiteDatabaseHelper) {

        RBApplication.getInstance().getGraph().inject(this);

        buttonDao = ormLiteDatabaseHelper.getButtonDao();

        bus.register(this);
    }

    public void createOrUpdateButton(final Button dirtyButton) {
        buttonDao.createOrUpdate(dirtyButton);
    }

    public void clearStateOfAllButtons() {
        UpdateBuilder<Button, Long> updateBuilder = buttonDao.updateBuilder();
        try {
            updateBuilder.updateColumnValue(Button.STATE_COLUMN_NAME, ButtonState.OFFLINE);
            int clearedButtons = updateBuilder.update();
            Log.d("Cleared state of '" + clearedButtons + "' buttons.");
        } catch (SQLException s) {
            Log.e("Exception while clearing state of all buttons.");
        }
    }

    /**
     * These are buttons that are not only 'connected', but that are actively
     * sending data back (and responding to data change requests)
     */
    public List<Button> getActivelyCommunicatingButtons() {
        return getButtons(null, true);
    }

    public Optional<Button> getButton(final String buttonId) {
        Button button = null;
        List<Button> buttons = getButtons(Arrays.asList(new String[] {buttonId}), false);
        if (buttons != null && !buttons.isEmpty()) {
            button = buttons.get(0);
        }

        return Optional.fromNullable(button);
    }

    private List<Button> getButtons(final List<String> buttonIdList, final boolean activelyCommunicatingOnly) {

        List<Button> buttons;

        QueryBuilder<Button, Long> queryBuilder = buttonDao.queryBuilder();
        try {
            Where<Button, Long> where = queryBuilder.where();

            if (buttonIdList != null && !buttonIdList.isEmpty()) {
                where.in(Button.ID_COLUMN_NAME, buttonIdList);
            }

            if (activelyCommunicatingOnly) {
                if (buttonIdList != null && !buttonIdList.isEmpty()) {
                    where.and();
                }

                where.or(where.eq(Button.STATE_COLUMN_NAME, ButtonState.OFF_PENDING),
                         where.eq(Button.STATE_COLUMN_NAME, ButtonState.OFF),
                         where.eq(Button.STATE_COLUMN_NAME, ButtonState.ON_PENDING),
                         where.eq(Button.STATE_COLUMN_NAME, ButtonState.ON));
            }

            PreparedQuery<Button> preparedQuery = queryBuilder.prepare();
            buttons = buttonDao.query(preparedQuery);
        } catch (SQLException s) {
            Log.e("Exception while retrieving button.", s);
            buttons = null;
        }

        return buttons;
    }

    public void setButtonAutoMode(String buttonId, boolean enabled) {
        Optional<Button> buttonOptional = getButton(buttonId);
        if (buttonOptional.isPresent()) {
            Button button = buttonOptional.get();

            button.setAutoModeEnabled(enabled);
            createOrUpdateButton(button);
        }
    }

    public void setButtonEnabled(String buttonId, boolean enabled) {
        Optional<Button> buttonOptional = getButton(buttonId);
        if (buttonOptional.isPresent()) {
            Button button = buttonOptional.get();

            button.setEnabled(enabled);
            createOrUpdateButton(button);

            // NJD TODO - DataBinding would help with this!
            bus.post(new ButtonUpdatedEvent(buttonId));
        }
    }
}
