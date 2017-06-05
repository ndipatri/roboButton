package com.ndipatri.iot.roboButton.fragments;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.support.design.widget.Snackbar;
import android.support.v4.app.Fragment;
import android.support.v7.widget.LinearLayoutManager;
import android.support.v7.widget.RecyclerView;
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

import java.io.File;
import java.io.IOException;

import javax.inject.Inject;

import io.realm.Realm;
import io.realm.RealmResults;

public class ButtonsFragment extends Fragment {

    private static RoboLogger Log = new RoboLogger(ButtonsFragment.class);

    @Inject
    ButtonDao buttonDao;

    private Realm realm;

    protected ButtonsAdapter buttonsAdapter;

    public enum MODE {
        NEARBY,
        ALL,;
    }

    public static ButtonsFragment newInstance(MODE mode) {

        ButtonsFragment buttonsFragment = new ButtonsFragment();
        Bundle args = new Bundle();
        buttonsFragment.setArguments(args);

        buttonsFragment.setMode(mode);

        return buttonsFragment;
    }

    public ButtonsFragment() {
        RBApplication.getInstance().getGraph().inject(this);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {

        RecyclerView recyclerView = (RecyclerView) inflater.inflate(R.layout.fragment_nearby_buttons, container, false);

        realm = Realm.getDefaultInstance();

        RealmResults<Button> relevantButtons =
                getMode().equals(MODE.ALL) ? buttonDao.getAllConnectedButtons(realm) :
                                             buttonDao.getAllNearbyButtons(realm);

        ButtonsAdapter adapter = new ButtonsAdapter(relevantButtons);
        recyclerView.setAdapter(adapter);
        recyclerView.setHasFixedSize(true);
        recyclerView.setLayoutManager(new LinearLayoutManager(getActivity()));

        return recyclerView;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();

        if (null != buttonsAdapter) {
            buttonsAdapter.stop();
        }

        realm.close();
    }

    public class ButtonsAdapter extends RecyclerView.Adapter<ViewHolder> {

        RealmResults<Button> buttons;

        public ButtonsAdapter(RealmResults<Button> buttons) {

            this.buttons = buttons;
            buttons.addChangeListener(element -> {
                Log.d("Button list updated: " + buttons);
                notifyDataSetChanged();
            });
        }

        public void stop() {
            if (null != buttons) {
                buttons.removeAllChangeListeners();
            }
        }

        @Override
        public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            return new ViewHolder(LayoutInflater.from(parent.getContext()), parent);
        }

        @Override
        public void onBindViewHolder(ViewHolder holder, int position) {
            Button button = buttons.get(position);

            holder.button = button;
            holder.statusImageView.setImageResource(ButtonState.valueOf(button.getState()).drawableResourceId);
            holder.nameTextView.setText(button.getName());

            if (ButtonState.valueOf(button.getState()).uiClickable) {
                holder.progressView.setVisibility(View.INVISIBLE);
                holder.progressView.stop();
            } else {
                holder.progressView.setVisibility(View.VISIBLE);
                holder.progressView.start(ButtonState.valueOf(button.getState()));
            }

            updateButtonImage(button, holder.buttonImageView);
        }

        private void updateButtonImage(Button button, ImageView buttonImageView) {
            File buttonPhotoFile = button.getPhotoFile(getActivity().getFilesDir(), ButtonState.valueOf(button.getState()));

            if (buttonPhotoFile.exists()) {

                /* Get the size of the ImageView */
                int targetW = buttonImageView.getWidth();
                int targetH = buttonImageView.getHeight();

                /* Get the size of the image */
                BitmapFactory.Options bmOptions = new BitmapFactory.Options();
                bmOptions.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(buttonPhotoFile.getAbsolutePath(), bmOptions);
                int photoW = bmOptions.outWidth;
                int photoH = bmOptions.outHeight;

                /* Figure out which way needs to be reduced less */
                int scaleFactor = 1;
                if ((targetW > 0) || (targetH > 0)) {
                    scaleFactor = Math.min(photoW / targetW, photoH / targetH);
                }

                /* Set bitmap options to scale the image decode target */
                bmOptions.inJustDecodeBounds = false;
                bmOptions.inSampleSize = scaleFactor;
                bmOptions.inPurgeable = true;

                /* Decode the JPEG file into a Bitmap */
                Bitmap bitmap = BitmapFactory.decodeFile(buttonPhotoFile.getAbsolutePath(), bmOptions);

                /* Associate the Bitmap to the ImageView */
                buttonImageView.setImageBitmap(bitmap);
                buttonImageView.setVisibility(View.VISIBLE);
            } else {
                buttonImageView.setVisibility(View.INVISIBLE);
            }
        }

        @Override
        public int getItemCount() {
            return buttons.size();
        }
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        Button button;
        ImageView statusImageView;
        TextView nameTextView;
        ProgressView progressView;
        ImageView buttonImageView;

        public ViewHolder(LayoutInflater inflater, ViewGroup parent) {
            super(inflater.inflate(R.layout.card_button, parent, false));

            statusImageView = (ImageView) itemView.findViewById(R.id.statusImageView);
            nameTextView = (TextView) itemView.findViewById(R.id.titleTextView);
            progressView = (ProgressView) itemView.findViewById(R.id.progressView);
            buttonImageView = (ImageView) itemView.findViewById(R.id.buttonImageView);

            statusImageView.setOnClickListener(v -> {
                if (ButtonState.valueOf(button.getState()).uiClickable) {
                    Snackbar.make(v, "Toggling Button ...", Snackbar.LENGTH_LONG).show();
                    Intent toggleIntent = new Intent(SystemStateService.BUTTON_TOGGLE_INTENT_ACTION);
                    toggleIntent.putExtra(SystemStateService.BUTTON_ID, button.getId());
                    getActivity().sendBroadcast(toggleIntent);
                }
            });

            View editImageButton = itemView.findViewById(R.id.editImageButton);
            editImageButton.setOnClickListener(v -> {
                ButtonDetailsDialogFragment dialog = ButtonDetailsDialogFragment.newInstance(button.getId());
                dialog.show(getFragmentManager().beginTransaction(), "button details dialog");
            });
        }
    }

    public MODE getMode() {
        return MODE.valueOf(getArguments().getString("mode"));
    }

    private void setMode(MODE mode) {
        getArguments().putString("mode", mode.name());
    }
}
