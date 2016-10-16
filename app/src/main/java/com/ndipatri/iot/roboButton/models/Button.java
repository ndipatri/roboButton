package com.ndipatri.iot.roboButton.models;

import com.j256.ormlite.field.DatabaseField;
import com.j256.ormlite.table.DatabaseTable;
import com.ndipatri.iot.roboButton.enums.ButtonState;

@DatabaseTable(tableName = "buttons")
public class Button {

    public Button() {}

    public Button(final Button button) {
        this.id = button.id;
        this.name = button.name;
        this.autoModeEnabled = button.autoModeEnabled;
        this.state = button.state;
    }

    public Button(final String id, final String name, final boolean autoModeEnabled) {
        this.id = id;
        this.name = name;
        this.autoModeEnabled = autoModeEnabled;
    }

    public static final String ID_COLUMN_NAME = "id";
    @DatabaseField(id = true, columnName = ID_COLUMN_NAME)
    private String id;

    public static final String NAME_COLUMN_NAME = "name";
    @DatabaseField(columnName = NAME_COLUMN_NAME)
    private String name;

    public static final String AUTOMODEENABLED_COLUMN_NAME = "auto_mode_enabled";
    @DatabaseField(columnName = AUTOMODEENABLED_COLUMN_NAME)
    private boolean autoModeEnabled;

    public static final String STATE_COLUMN_NAME = "state";
    @DatabaseField(columnName = STATE_COLUMN_NAME, defaultValue = "CONNECTED_BUT_NO_DATA_YET")
    private ButtonState state;

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isAutoModeEnabled() {
        return autoModeEnabled;
    }

    public void setAutoModeEnabled(boolean autoModeEnabled) {
        this.autoModeEnabled = autoModeEnabled;
    }

    public ButtonState getState() {
        return state;
    }

    public void setState(ButtonState state) {
        this.state = state;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        Button button = (Button) o;

        return autoModeEnabled == button.autoModeEnabled && !(id != null ? !id.equals(button.id) : button.id != null) && (name != null ? !name.equals(button.name) : button.name != null);
    }

    @Override
    public int hashCode() {
        int result = id != null ? id.hashCode() : 0;
        result = 31 * result + (name != null ? name.hashCode() : 0);
        result = 31 * result + (autoModeEnabled ? 1 : 0);
        return result;
    }

    public boolean isEnabled() {
        return state != ButtonState.DISABLED;
    }

    @Override
    public String toString() {
        return "Button{" +
                "id='" + id + '\'' +
                ", name='" + name + '\'' +
                ", autoModeEnabled=" + autoModeEnabled +
                ", state=" + state +
                '}';
    }
}
