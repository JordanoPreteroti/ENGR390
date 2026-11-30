package com.coen390.engr390.view;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.coen390.engr390.R;
import com.coen390.engr390.data.DatabaseHelper;
import com.coen390.engr390.model.Profile;

import java.util.List;
import android.widget.Toast;

/** Screen (b): everyone in the group with their current BAC. */
public class ProfilesActivity extends BaseActivity implements ProfileAdapter.Listener {

    private DatabaseHelper db;
    private ProfileAdapter adapter;
    private TextView tvEmpty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profiles);
        setTitle("Profiles");
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        db = DatabaseHelper.getInstance(this);
        tvEmpty = findViewById(R.id.tvEmpty);

        RecyclerView rv = findViewById(R.id.rvProfiles);
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
        adapter = new ProfileAdapter(this);
        rv.setAdapter(adapter);

        Button btnAdd = findViewById(R.id.btnAddProfile);
        Button btnLeaderboard = findViewById(R.id.btnLeaderboard);
        Button btnClearSession = findViewById(R.id.btnClearSession);
        btnAdd.setOnClickListener(v -> showAddProfileOptions());
        btnLeaderboard.setOnClickListener(v ->
                startActivity(new Intent(this, LeaderboardActivity.class)));
        btnClearSession.setOnClickListener(v -> confirmClearSession());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh(); // picks up new results when coming back from a test
    }

    private void refresh() {
        List<Profile> profiles = db.getSessionProfiles();
        adapter.setProfiles(profiles);
        tvEmpty.setVisibility(profiles.isEmpty() ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onProfileClick(Profile profile) {
        Intent i = new Intent(this, TestActivity.class);
        i.putExtra(TestActivity.EXTRA_PROFILE_ID, profile.getId());
        startActivity(i);
    }


    @Override
    public void onProfileLongClick(Profile profile) {
        String[] options = {"Edit weight", "Delete profile"};

        new AlertDialog.Builder(this)
                .setTitle(profile.getName())
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        showEditWeightDialog(profile);
                    } else {
                        confirmDeleteProfile(profile);
                    }
                })
                .show();
    }


    private void showEditWeightDialog(Profile profile) {
        View form = getLayoutInflater()
                .inflate(R.layout.dialog_edit_weight, null);

        EditText etWeight = form.findViewById(R.id.etEditWeight);

        // Show the user's current weight.
        etWeight.setText(String.valueOf(profile.getWeightKg()));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Edit weight: " + profile.getName())
                .setView(form)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d ->
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener(v -> {
                            double weight;

                            try {
                                weight = Double.parseDouble(
                                        etWeight.getText().toString().trim()
                                );
                            } catch (NumberFormatException e) {
                                etWeight.setError("Enter a valid weight in kg");
                                return;
                            }

                            if (!Double.isFinite(weight)
                                    || weight < 30 || weight > 300) {
                                etWeight.setError(
                                        "Weight must be between 30 and 300 kg"
                                );
                                return;
                            }

                            int updated = db.updateProfileWeight(
                                    profile.getId(), weight
                            );

                            if (updated != 1) {
                                Toast.makeText(this,
                                        "Could not update profile",
                                        Toast.LENGTH_SHORT).show();
                                return;
                            }

                            dialog.dismiss();
                            refresh();
                        })
        );

        dialog.show();
    }

    private void confirmDeleteProfile(Profile profile) {
        new AlertDialog.Builder(this)
                .setTitle("Delete " + profile.getName() + "?")
                .setMessage("Their reading history will also be deleted.")
                .setPositiveButton("Delete", (d, w) -> {
                    db.deleteProfile(profile.getId());
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAddProfileDialog() {
        View form = getLayoutInflater().inflate(R.layout.dialog_add_profile, null);
        EditText etName = form.findViewById(R.id.etName);
        EditText etWeight = form.findViewById(R.id.etWeight);
        RadioGroup rgSex = form.findViewById(R.id.rgSex);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Add profile")
                .setView(form)
                .setPositiveButton("Add", null) // set below so we can validate first
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String name = etName.getText().toString().trim();
                    if (name.isEmpty()) {
                        etName.setError("Enter a name");
                        return;
                    }
                    double weight;
                    try {
                        weight = Double.parseDouble(etWeight.getText().toString().trim());
                    } catch (NumberFormatException e) {
                        etWeight.setError("Enter a weight in kg");
                        return;
                    }
                    if (weight < 30 || weight > 300) {
                        etWeight.setError("Enter a weight between 30 and 300 kg");
                        return;
                    }
                    String sex = rgSex.getCheckedRadioButtonId() == R.id.rbFemale ? "F" : "M";

                    db.addProfile(name, weight, sex);
                    dialog.dismiss();
                    refresh();
                }));
        dialog.show();
    }

    private void showAddProfileOptions() {
        String[] options = {"Create new profile", "Add existing profile"};

        new AlertDialog.Builder(this)
                .setTitle("Add profile")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        showAddProfileDialog();
                    } else {
                        showExistingProfilesDialog();
                    }
                })
                .show();
    }

    private void showExistingProfilesDialog() {
        List<Profile> available = db.getAvailableProfiles();

        if (available.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Existing profiles")
                    .setMessage("No saved profiles are available to add.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }

        String[] names = new String[available.size()];
        boolean[] selected = new boolean[available.size()];

        for (int i = 0; i < available.size(); i++) {
            names[i] = available.get(i).getName();
        }

        new AlertDialog.Builder(this)
                .setTitle("Add existing profiles")
                .setMultiChoiceItems(names, null,
                        (dialog, which, isChecked) -> {
                            selected[which] = isChecked;
                        })
                .setPositiveButton("Add selected", (dialog, which) -> {
                    for (int i = 0; i < available.size(); i++) {
                        if (selected[i]) {
                            db.addExistingToSession(
                                    available.get(i).getId()
                            );
                        }
                    }
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmClearSession() {
        new AlertDialog.Builder(this)
                .setTitle("Clear current session?")
                .setMessage("All participants will be removed from the current session. Their saved profiles and reading history will be kept.")
                .setPositiveButton("Clear Session", (dialog, which) -> {
                    db.clearSession();
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
