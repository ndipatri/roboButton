package com.ndipatri.iot.roboButton.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.services.SystemStateService;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.ndipatri.iot.roboButton.views.ProgressView;

import javax.inject.Inject;

import butterknife.InjectView;
import butterknife.Views;
import io.realm.Realm;

public class ButtonFragment extends Fragment {

    private static RoboLogger Log = new RoboLogger(ButtonFragment.class);

    @Inject
    ButtonDao buttonDao;

    // This is a 'live' Realm object.
    private Button liveButton;

    private Realm realm;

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

        rootView.setOnLongClickListener(v -> {

            ButtonDetailsDialogFragment dialog = ButtonDetailsDialogFragment.newInstance(getButtonId());
            dialog.show(getFragmentManager().beginTransaction(), "button details dialog");

            return false;
        });

        return rootView;
    }

    @Override
    public void onResume() {
        super.onResume();

        realm = Realm.getDefaultInstance();

        liveButton = buttonDao.getButtonById(realm, getButtonId());
        if (null != liveButton) {

            getView().setOnClickListener(v -> {
                if (ButtonState.valueOf(liveButton.getState()).uiClickable) {
                    Log.d("Button Pressed!");
                    imageView.setAlpha(.75f); // so the user has immediate feedback before
                                              // actual button state changes to 'pending' state.
                    Intent toggleIntent = new Intent(SystemStateService.BUTTON_TOGGLE_INTENT_ACTION);
                    toggleIntent.putExtra(SystemStateService.BUTTON_ID, getButtonId());
                    getActivity().sendBroadcast(toggleIntent);
                }
            });

            // Here we track any changes to our live button!
            liveButton.addChangeListener(element -> {
                Log.d("Button change detected ...");
                ButtonFragment.this.updateButtonVisualState();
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

        if (null != liveButton) {
            liveButton.removeAllChangeListeners();
        }

        realm.close();
    }

    public String getButtonId() {
        return getArguments().getString("buttonId");
    }

    private void setButtonId(String buttonId) {
        getArguments().putString("buttonId", buttonId);
    }

    private void updateButtonVisualState() {

        Log.d("New button state '" + liveButton.getState() + "'.");
        imageView.setAlpha(1f);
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

    @Override
    public String toString() {
        return "ButtonFragment{" +
                "liveButton=" + liveButton +
                '}';
    }
}
