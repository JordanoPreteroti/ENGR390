
package com.coen390.engr390.view;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.coen390.engr390.R;
import com.coen390.engr390.data.DatabaseHelper;
import com.coen390.engr390.model.Profile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ProfileManagementActivity extends BaseActivity {

    private DatabaseHelper db;
    private ArrayAdapter<String> adapter;

    private final List<Profile> profiles = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_profile_management);
        setTitle("Profile Management");

        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        db = DatabaseHelper.getInstance(this);

        ListView listView = findViewById(R.id.lvSavedProfiles);

        adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_list_item_1,
                new ArrayList<>()
        );

        listView.setAdapter(adapter);

        listView.setEmptyView(
                findViewById(R.id.tvEmptyProfiles)
        );

        // Clicking a saved profile opens its management options.
        listView.setOnItemClickListener(
                (parent, view, position, id) ->
                        showProfileOptions(profiles.get(position))
        );

        // Create a profile without adding it to the session.
        findViewById(R.id.btnCreateProfile)
                .setOnClickListener(v -> showProfileEditor(null));

        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (db != null && adapter != null) {
            refresh();
        }
    }

    private void refresh() {
        profiles.clear();
        profiles.addAll(db.getAllProfiles());

        adapter.clear();

        for (Profile profile : profiles) {
            String sex = profile.getSex().equals("F")
                    ? "Female" : "Male";

            String row = String.format(
                    Locale.US,
                    "%s  —  %.1f kg  —  %s",
                    profile.getName(),
                    profile.getWeightKg(),
                    sex
            );

            adapter.add(row);
        }

        adapter.notifyDataSetChanged();
    }

    private void showProfileOptions(Profile profile) {
        String[] options = {
                "Edit profile",
                "Delete profile"
        };

        new AlertDialog.Builder(this)
                .setTitle(profile.getName())
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        showProfileEditor(profile);
                    } else {
                        confirmDeleteProfile(profile);
                    }
                })
                .show();
    }

    private void showProfileEditor(Profile profile) {
        View form = getLayoutInflater()
                .inflate(R.layout.dialog_add_profile, null);

        EditText etName = form.findViewById(R.id.etName);
        EditText etWeight = form.findViewById(R.id.etWeight);
        RadioGroup rgSex = form.findViewById(R.id.rgSex);

        boolean editing = profile != null;

        // Fill in the existing information when editing.
        if (editing) {
            etName.setText(profile.getName());

            etWeight.setText(
                    String.valueOf(profile.getWeightKg())
            );

            rgSex.check(
                    profile.getSex().equals("F")
                            ? R.id.rbFemale
                            : R.id.rbMale
            );
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(editing ? "Edit profile" : "Create profile")
                .setView(form)
                .setPositiveButton(editing ? "Save" : "Create", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d ->
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener(v -> {

                            String name = etName.getText()
                                    .toString().trim();

                            if (name.isEmpty()) {
                                etName.setError("Enter a name");
                                return;
                            }

                            double weight;

                            try {
                                weight = Double.parseDouble(
                                        etWeight.getText()
                                                .toString().trim()
                                );
                            } catch (NumberFormatException e) {
                                etWeight.setError(
                                        "Enter a valid weight in kg"
                                );
                                return;
                            }

                            if (!Double.isFinite(weight)
                                    || weight < 30 || weight > 300) {
                                etWeight.setError(
                                        "Enter a weight between 30 and 300 kg"
                                );
                                return;
                            }

                            String sex =
                                    rgSex.getCheckedRadioButtonId()
                                            == R.id.rbFemale ? "F" : "M";

                            boolean success;

                            if (editing) {
                                success = db.updateProfile(
                                        profile.getId(),
                                        name,
                                        weight,
                                        sex
                                ) == 1;
                            } else {
                                success = db.addSavedProfile(
                                        name,
                                        weight,
                                        sex
                                ) != -1;
                            }

                            if (!success) {
                                Toast.makeText(
                                        this,
                                        "Could not save profile",
                                        Toast.LENGTH_SHORT
                                ).show();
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
                .setMessage(
                        "This permanently deletes the profile and its "
                                + "reading history. This cannot be undone."
                )
                .setPositiveButton("Delete", (dialog, which) -> {
                    db.deleteProfile(profile.getId());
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
