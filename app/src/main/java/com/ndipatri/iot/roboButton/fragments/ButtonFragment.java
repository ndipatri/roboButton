package com.ndipatri.iot.roboButton.fragments;

import android.app.Fragment;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.events.ToggleButtonStateRequest;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.ndipatri.iot.roboButton.views.ProgressView;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;
import io.realm.RealmChangeListener;
import io.realm.RealmModel;

/**
 * It is assumed that this Fragment is created with the 'buttonId' of a button that is currently
 * communicating with our application.
 * <p>
 * This fragment maintains a visual representation of the current state of the associated button.
 * <p>
 * By tapping on the button, you request to toggle the current state of the device.  While this
 * request is pending, the button will be shown 'yellow'.  The 'ON' state is green; the 'OFF' state
 * is red.  A request is executed by emitting a 'ButtonStateChangeRequest event on the Otto bus.
 * <p>
 * Long-pressing on the button launches the ButtonDetailsDialogFragment.
 * <p>
 * In addition to responding to user input, this fragment also listens for incoming 'ButtonStateChange'
 * events over the Otto bus.
 * <p>
 * The current button state is maintained by the ButtonDao; this fragment is stateless.
 * <p>
 * This fragment does not have to worry about button communication fails.  When the real button is no longer
 * communicating with this application, this fragment will be destroyed automatically.
 */
public class ButtonFragment extends Fragment {

    private static RoboLogger Log = new RoboLogger(ButtonFragment.class);

    @Inject
    BusProvider bus;

    @Inject
    ButtonDao buttonDao;

    // This is a 'live' Realm object.  As such, it should not be modified
    // only observed.
    private Button liveButton;

    // ButterKnife Injected Views
    protected
    @InjectView(R.id.buttonImageView)
    ImageView imageView;
    protected
    @InjectView(R.id.progressView)
    ProgressView progressView;
    protected
    @InjectView(R.id.buttonLabelTextView)
    TextView buttonLabelTextView;

    public ButtonFragment() {
        RBApplication.getInstance().getGraph().inject(this);
    }

    public static ButtonFragment newInstance(String buttonId) {

        ButtonFragment buttonFragment = new ButtonFragment();
        Bundle args = new Bundle();
        buttonFragment.setArguments(args);

        buttonFragment.setButtonId(buttonId);

        return buttonFragment;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View rootView = inflater.inflate(R.layout.fragment_button, container, false);

        // Use ButterKnife for view injection (http://jakewharton.github.io/butterknife/)
        Views.inject(this, rootView);

        rootView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {

                ButtonDetailsDialogFragment dialog = ButtonDetailsDialogFragment.newInstance(getButtonId());
                dialog.show(getFragmentManager().beginTransaction(), "button details dialog");

                return false;
            }
        });

        return rootView;
    }

    @Override
    public void onResume() {
        super.onResume();

        bus.register(this);

        Optional<Button> buttonOptional = buttonDao.getLiveButton(getButtonId());
        if (buttonOptional.isPresent()) {
            liveButton = buttonOptional.get();

            getView().setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Button button = buttonOptional.get();
                    if (ButtonState.valueOf(button.getState()).uiClickable) {
                        Log.d("Button Pressed!");
                        bus.post(new ToggleButtonStateRequest(ButtonFragment.this.getButtonId()));
                    }
                }
            });

            // Here we track any changes to our live button!
            liveButton.addChangeListener(new RealmChangeListener<RealmModel>() {
                @Override
                public void onChange(RealmModel element) {
                    ButtonFragment.this.updateButtonVisualState();
                }
            });

        } else {
            // Expect to be destroyed
            return;
        }

        updateButtonVisualState();
    }

    @Override
    public void onPause() {
        super.onPause();

        bus.unregister(this);
    }

    private String getButtonId() {
        return getArguments().getString("buttonId");
    }

    private void setButtonId(String buttonId) {
        getArguments().putString("buttonId", buttonId);
    }

    private void updateButtonVisualState() {

        Log.d("Settings new button state '" + liveButton.getState() + "'.");
        imageView.setImageResource(ButtonState.valueOf(liveButton.getState()).drawableResourceId);
        buttonLabelTextView.setText(liveButton.getName());

        if (ButtonState.valueOf(liveButton.getState()).uiClickable) {
            progressView.setVisibility(View.INVISIBLE);
            progressView.stop();
        } else {
            progressView.setVisibility(View.VISIBLE);
            progressView.start(ButtonState.valueOf(liveButton.getState()));
        }
    }
}
