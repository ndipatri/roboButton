package com.ndipatri.iot.roboButton.fragments;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.databinding.DataBindingUtil;
import android.databinding.Observable;
import android.os.Bundle;
import android.support.v4.app.DialogFragment;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.SeekBar;
import android.widget.TextView;

import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.databinding.DialogStillnessTuningBinding;
import com.ndipatri.iot.roboButton.events.StillnessSettingsChangedEvent;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

import butterknife.Views;

public class StillnessTuningDialogFragment extends DialogFragment {

    private static RoboLogger Log = new RoboLogger(StillnessTuningDialogFragment.class);

    @Inject
    BusProvider bus;

    DialogStillnessTuningBinding viewBinding;

    public StillnessTuningDialogFragment() {
        RBApplication.getInstance().getGraph().inject(this);
    }

    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {

        AlertDialog.Builder builder = new AlertDialog.Builder(getActivity());

        String dialogTitle = getResources().getString(R.string.stillness_tuning);
        TextView titleView = new TextView(getActivity());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        titleView.setText(dialogTitle);
        titleView.setGravity(Gravity.CENTER);

        viewBinding = DataBindingUtil.inflate(LayoutInflater.from(getActivity()), R.layout.dialog_stillness_tuning, null, false);

        viewBinding.addOnPropertyChangedCallback(new Observable.OnPropertyChangedCallback() {
            @Override
            public void onPropertyChanged(Observable observable, int i) {
                Log.d("Property changed: observable=" + observable + ", i=" + i + ".");
            }
        });

        View dialogView = viewBinding.getRoot();

        // Use ButterKnife for view injection (http://jakewharton.github.io/butterknife/)
        Views.inject(this, dialogView);

        builder.setTitle(dialogTitle)
                //.setCustomTitle(titleView)
                .setView(dialogView)
                .setNeutralButton("Done", new DialogInterface.OnClickListener() {

                    @Override
                    public void onClick(DialogInterface dialog, int which) {

                        // NJD TODO - save values...

                    }
                });

        Dialog dialog = builder.create();

        dialog.getWindow().getAttributes().windowAnimations = R.style.slideup_dialog_animation;
        dialog.setCanceledOnTouchOutside(false);

        initializeViews();

        return dialog;
    }

    protected void initializeViews() {
        viewBinding.setPopulationSize(RBApplication.getInstance().getStillnessTuning_PopulationSize());
        viewBinding.setSamplesPerCycle(RBApplication.getInstance().getStillnessTuning_SamplesPerCycle());
        viewBinding.setQuietIntervalSeconds(RBApplication.getInstance().getStillnessTuning_QuietInterval());

        viewBinding.populationSizeSeekbar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar seekBar, int newValue, boolean b) {
                        viewBinding.setPopulationSize(newValue);
                        RBApplication.getInstance().setStillnessTuning_PopulationSize(newValue);
                        bus.post(new StillnessSettingsChangedEvent());
                    }

                    @Override
                    public void onStartTrackingTouch(SeekBar seekBar) {

                    }

                    @Override
                    public void onStopTrackingTouch(SeekBar seekBar) {

                    }
                }
        );

        viewBinding.samplesPerCycleSeekbar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar seekBar, int newValue, boolean b) {
                        viewBinding.setSamplesPerCycle(newValue);
                        RBApplication.getInstance().setStillnessTuning_SamplesPerCycle(newValue);
                        bus.post(new StillnessSettingsChangedEvent());
                    }

                    @Override
                    public void onStartTrackingTouch(SeekBar seekBar) {

                    }

                    @Override
                    public void onStopTrackingTouch(SeekBar seekBar) {

                    }
                }
        );

        viewBinding.quietIntervalSeekbar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar seekBar, int newValue, boolean b) {
                        viewBinding.setQuietIntervalSeconds(newValue);
                        RBApplication.getInstance().setStillnessTuning_QuietInterval(newValue);
                        bus.post(new StillnessSettingsChangedEvent());
                    }

                    @Override
                    public void onStartTrackingTouch(SeekBar seekBar) {

                    }

                    @Override
                    public void onStopTrackingTouch(SeekBar seekBar) {

                    }
                }
        );
    }

    @Override
    public void onPause() {
        super.onPause();
        bus.unregister(this);
    }

    @Override
    public void onResume() {
        super.onResume();
        bus.register(this);
    }
}

