package com.example.eventplanner;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.eventplanner.databinding.ActivityMainBinding;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONObject;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class MainActivity extends AppCompatActivity implements EventAdapter.EventActions {

    private static final String TAG = "EventPlanner";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final String DEFAULT_CATEGORY = "General";
    private static final String[] CATEGORY_VALUES = {"General", "Work", "Personal", "Travel", "Learning", "Errand"};

    private ActivityMainBinding binding;
    private DashboardAdapter adapter;
    private EventApi api;
    private final List<Event> allEvents = new ArrayList<>();
    private ActivityResultLauncher<Intent> authLauncher;
    private boolean awaitingAuth;
    private String searchQuery = "";
    private String selectedCategoryFilter;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        api = ApiClient.getEventApi();
        adapter = new DashboardAdapter(this);
        binding.eventList.setLayoutManager(new LinearLayoutManager(this));
        binding.eventList.setAdapter(adapter);
        binding.addEvent.setOnClickListener(v -> showEventDialog(null));
        binding.topAppBar.inflateMenu(R.menu.menu_main);
        binding.topAppBar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_logout) {
                logout();
                return true;
            }
            return false;
        });

        setupFilterRow();

        authLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            awaitingAuth = false;
            if (result.getResultCode() == RESULT_OK) {
                ApiClient.setAuthToken(SessionManager.getToken(this));
                loadEvents();
            } else {
                finish();
            }
        });

        ensureAuthenticated();
    }

    private void setupFilterRow() {
        binding.inputSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s == null ? "" : s.toString();
                applyFilters();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        ArrayAdapter<CharSequence> filterAdapter = ArrayAdapter.createFromResource(
                this,
                R.array.event_categories_filter,
                android.R.layout.simple_list_item_1);
        binding.inputFilterCategory.setAdapter(filterAdapter);
        binding.inputFilterCategory.setText(getString(R.string.category_all), false);
        selectedCategoryFilter = getString(R.string.category_all);
        binding.inputFilterCategory.setOnItemClickListener((parent, view, position, id) -> {
            Object item = parent.getItemAtPosition(position);
            selectedCategoryFilter = item == null ? getString(R.string.category_all) : item.toString();
            applyFilters();
        });
    }

    private void ensureAuthenticated() {
        String token = SessionManager.getToken(this);
        if (TextUtils.isEmpty(token)) {
            if (!awaitingAuth) {
                awaitingAuth = true;
                authLauncher.launch(new Intent(this, AuthActivity.class));
            }
        } else {
            ApiClient.setAuthToken(token);
            loadEvents();
        }
    }

    private void loadEvents() {
        if (awaitingAuth) {
            return;
        }
        binding.progress.setVisibility(View.VISIBLE);
        binding.emptyView.setVisibility(View.GONE);
        api.getEvents().enqueue(new Callback<List<Event>>() {
            @Override
            public void onResponse(Call<List<Event>> call, Response<List<Event>> response) {
                binding.progress.setVisibility(View.GONE);
                if (response.isSuccessful() && response.body() != null) {
                    allEvents.clear();
                    allEvents.addAll(response.body());
                    applyFilters();
                } else {
                    handleError(response, "Failed to load events");
                }
            }

            @Override
            public void onFailure(Call<List<Event>> call, Throwable t) {
                binding.progress.setVisibility(View.GONE);
                Log.e(TAG, "Failed to load events", t);
                showMessage("Network error: " + t.getMessage());
                updateEmptyState(adapter.getItemCount() == 0);
            }
        });
    }

    private void applyFilters() {
        if (awaitingAuth) {
            return;
        }
        List<Event> filtered = new ArrayList<>();
        for (Event event : allEvents) {
            if (!matchesSearch(event) || !matchesCategoryFilter(event)) {
                continue;
            }
            filtered.add(event);
        }
        List<DashboardSection> sections = buildSections(filtered);
        adapter.setSections(sections);
        updateEmptyState(filtered.isEmpty());
    }

    private boolean matchesSearch(Event event) {
        if (TextUtils.isEmpty(searchQuery)) {
            return true;
        }
        String lower = searchQuery.toLowerCase(Locale.getDefault());
        return (event.getTitle() != null && event.getTitle().toLowerCase(Locale.getDefault()).contains(lower))
                || (event.getLocation() != null && event.getLocation().toLowerCase(Locale.getDefault()).contains(lower))
                || (event.getDescription() != null && event.getDescription().toLowerCase(Locale.getDefault()).contains(lower));
    }

    private boolean matchesCategoryFilter(Event event) {
        if (TextUtils.isEmpty(selectedCategoryFilter) || getString(R.string.category_all).equalsIgnoreCase(selectedCategoryFilter)) {
            return true;
        }
        String category = sanitizeCategory(event.getCategory());
        return selectedCategoryFilter.equalsIgnoreCase(category);
    }

    private List<DashboardSection> buildSections(List<Event> events) {
        List<DashboardSection> sections = new ArrayList<>();
        LocalDate today = LocalDate.now();
        List<Event> todayEvents = new ArrayList<>();
        List<Event> upcomingEvents = new ArrayList<>();
        Map<String, List<Event>> byCategory = new LinkedHashMap<>();
        for (String category : CATEGORY_VALUES) {
            byCategory.put(category, new ArrayList<>());
        }

        for (Event event : events) {
            LocalDate eventDate = parseDate(event.getDate());
            if (eventDate != null) {
                if (eventDate.isEqual(today)) {
                    todayEvents.add(event);
                } else if (eventDate.isAfter(today)) {
                    upcomingEvents.add(event);
                }
            }
            String category = sanitizeCategory(event.getCategory());
            byCategory.computeIfAbsent(category, key -> new ArrayList<>()).add(event);
        }

        if (!todayEvents.isEmpty()) {
            sections.add(new DashboardSection(getString(R.string.today_section), todayEvents, DashboardSection.Type.TODAY));
        }

        if (!upcomingEvents.isEmpty()) {
            upcomingEvents.sort(Comparator.comparing(event -> parseDate(event.getDate()),
                    Comparator.nullsLast(Comparator.naturalOrder())));
            sections.add(new DashboardSection(getString(R.string.upcoming_section), upcomingEvents, DashboardSection.Type.UPCOMING));
        }

        for (Map.Entry<String, List<Event>> entry : byCategory.entrySet()) {
            if (entry.getValue().isEmpty()) {
                continue;
            }
            sections.add(new DashboardSection(getString(R.string.category_section, entry.getKey()), entry.getValue(), DashboardSection.Type.CATEGORY));
        }
        return sections;
    }

    private LocalDate parseDate(String raw) {
        if (TextUtils.isEmpty(raw)) {
            return null;
        }
        try {
            return LocalDate.parse(raw, DATE_FORMATTER);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private void showEventDialog(@Nullable Event existing) {
        LayoutInflater inflater = LayoutInflater.from(this);
        View dialogView = inflater.inflate(R.layout.dialog_event, null, false);
        EditText title = dialogView.findViewById(R.id.input_title);
        EditText date = dialogView.findViewById(R.id.input_date);
        EditText location = dialogView.findViewById(R.id.input_location);
        EditText description = dialogView.findViewById(R.id.input_description);
        AutoCompleteTextView categoryInput = dialogView.findViewById(R.id.input_category);
        setupCategoryDropdown(categoryInput);

        configureDatePicker(dialogView, date);

        if (existing != null) {
            title.setText(existing.getTitle());
            date.setText(existing.getDate());
            location.setText(existing.getLocation());
            description.setText(existing.getDescription());
            categoryInput.setText(sanitizeCategory(existing.getCategory()), false);
        } else {
            Calendar calendar = Calendar.getInstance();
            date.setText(String.format(Locale.getDefault(), "%04d-%02d-%02d",
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH) + 1,
                    calendar.get(Calendar.DAY_OF_MONTH)));
            categoryInput.setText(DEFAULT_CATEGORY, false);
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(existing == null ? R.string.add_event : R.string.edit_event)
                .setView(dialogView)
                .setPositiveButton(existing == null ? R.string.save : R.string.update, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.setOnShowListener(d -> {
            Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positive.setOnClickListener(v -> {
                if (!validateForm(title, date, location, categoryInput)) {
                    return;
                }
                if (existing == null) {
                    dialog.dismiss();
                    createEvent(title, date, location, description, categoryInput);
                } else {
                    dialog.dismiss();
                    updateEvent(existing.getId(), title, date, location, description, categoryInput);
                }
            });
        });
        dialog.show();
    }

    private void createEvent(EditText title, EditText date, EditText location, EditText description, AutoCompleteTextView categoryInput) {
        if (!validateForm(title, date, location, categoryInput)) {
            return;
        }

        Event event = buildEventFromInputs(title, date, location, description, categoryInput);

        api.createEvent(event).enqueue(new Callback<Event>() {
            @Override
            public void onResponse(Call<Event> call, Response<Event> response) {
                if (response.isSuccessful()) {
                    showMessage("Event saved");
                    loadEvents();
                } else {
                    handleError(response, "Unable to save event");
                }
            }

            @Override
            public void onFailure(Call<Event> call, Throwable t) {
                Log.e(TAG, "Create event failed", t);
                showMessage("Network error: " + t.getMessage());
            }
        });
    }

    private void updateEvent(long id, EditText title, EditText date, EditText location, EditText description, AutoCompleteTextView categoryInput) {
        if (!validateForm(title, date, location, categoryInput)) {
            return;
        }

        Event event = buildEventFromInputs(title, date, location, description, categoryInput);

        api.updateEvent(id, event).enqueue(new Callback<Event>() {
            @Override
            public void onResponse(Call<Event> call, Response<Event> response) {
                if (response.isSuccessful()) {
                    showMessage("Event updated");
                    loadEvents();
                } else {
                    handleError(response, "Unable to update event");
                }
            }

            @Override
            public void onFailure(Call<Event> call, Throwable t) {
                Log.e(TAG, "Update event failed", t);
                showMessage("Network error: " + t.getMessage());
            }
        });
    }

    private void deleteEvent(long id) {
        api.deleteEvent(id).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (response.isSuccessful()) {
                    showMessage("Event removed");
                    loadEvents();
                } else {
                    handleError(response, "Unable to delete");
                }
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                Log.e(TAG, "Delete event failed", t);
                showMessage("Network error: " + t.getMessage());
            }
        });
    }

    private void updateEmptyState(boolean showEmpty) {
        binding.emptyView.setVisibility(showEmpty ? View.VISIBLE : View.GONE);
        binding.eventList.setVisibility(showEmpty ? View.GONE : View.VISIBLE);
    }

    private void configureDatePicker(View dialogView, EditText dateInput) {
        TextInputLayout dateLayout = dialogView.findViewById(R.id.layout_date);
        View.OnClickListener showPicker = v -> showDatePicker(dateInput);
        dateInput.setOnClickListener(showPicker);
        if (dateLayout != null) {
            dateLayout.setEndIconOnClickListener(showPicker);
        }
    }

    private void showDatePicker(EditText dateInput) {
        Calendar calendar = Calendar.getInstance();
        String existing = dateInput.getText().toString().trim();
        if (existing.matches("\\d{4}-\\d{2}-\\d{2}")) {
            try {
                int year = Integer.parseInt(existing.substring(0, 4));
                int month = Integer.parseInt(existing.substring(5, 7)) - 1;
                int day = Integer.parseInt(existing.substring(8, 10));
                calendar.set(year, Math.max(month, 0), day);
            } catch (NumberFormatException ignored) {
                // Fall back to current date if parsing fails
            }
        }

        DatePickerDialog picker = new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) ->
                        dateInput.setText(String.format(Locale.getDefault(), "%04d-%02d-%02d", year, month + 1, dayOfMonth)),
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
        );
        picker.show();
    }

    private void setupCategoryDropdown(AutoCompleteTextView categoryInput) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_list_item_1,
                CATEGORY_VALUES);
        categoryInput.setAdapter(adapter);
    }

    private boolean validateForm(EditText titleInput, EditText dateInput, EditText locationInput, AutoCompleteTextView categoryInput) {
        boolean valid = true;
        valid &= validateRequired(titleInput, R.string.title_required);
        valid &= validateDate(dateInput);
        valid &= validateRequired(locationInput, R.string.location_required);
        valid &= validateCategory(categoryInput);
        return valid;
    }

    private boolean validateRequired(EditText input, int errorRes) {
        CharSequence text = input.getText();
        if (TextUtils.isEmpty(text) || TextUtils.isEmpty(text.toString().trim())) {
            input.setError(getString(errorRes));
            input.requestFocus();
            return false;
        }
        input.setError(null);
        return true;
    }

    private boolean validateCategory(AutoCompleteTextView input) {
        CharSequence text = input.getText();
        if (TextUtils.isEmpty(text)) {
            input.setError(getString(R.string.category_field));
            input.requestFocus();
            return false;
        }
        input.setError(null);
        return true;
    }

    private boolean validateDate(EditText dateInput) {
        CharSequence text = dateInput.getText();
        String value = text != null ? text.toString().trim() : "";
        if (TextUtils.isEmpty(value)) {
            dateInput.setError(getString(R.string.date_required));
            dateInput.requestFocus();
            return false;
        }
        if (!value.matches("\\d{4}-\\d{2}-\\d{2}")) {
            dateInput.setError(getString(R.string.invalid_date));
            dateInput.requestFocus();
            return false;
        }
        dateInput.setError(null);
        return true;
    }

    private Event buildEventFromInputs(EditText title, EditText date, EditText location, EditText description, AutoCompleteTextView categoryInput) {
        Event event = new Event();
        event.setTitle(title.getText().toString().trim());
        event.setDate(date.getText().toString().trim());
        event.setLocation(location.getText().toString().trim());
        event.setDescription(description.getText().toString().trim());
        event.setCategory(sanitizeCategory(categoryInput.getText().toString()));
        return event;
    }

    private String sanitizeCategory(String raw) {
        if (TextUtils.isEmpty(raw)) {
            return DEFAULT_CATEGORY;
        }
        for (String option : CATEGORY_VALUES) {
            if (option.equalsIgnoreCase(raw)) {
                return option;
            }
        }
        return DEFAULT_CATEGORY;
    }

    private void handleError(Response<?> response, String fallbackMessage) {
        if (response.code() == 401) {
            handleUnauthorized();
            return;
        }
        String message = fallbackMessage;
        try {
            if (response.errorBody() != null) {
                String errorString = response.errorBody().string();
                if (!errorString.isEmpty()) {
                    JSONObject json = new JSONObject(errorString);
                    if (json.has("error")) {
                        message = json.getString("error");
                    } else if (json.has("message")) {
                        message = json.getString("message");
                    }
                    Log.e(TAG, "API error (" + response.code() + "): " + errorString);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Unable to parse error body", e);
        }
        showMessage(message);
    }

    private void showMessage(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void handleUnauthorized() {
        SessionManager.clearToken(this);
        ApiClient.setAuthToken(null);
        adapter.setSections(null);
        updateEmptyState(true);
        showMessage("Please login to continue");
        ensureAuthenticated();
    }

    private void logout() {
        SessionManager.clearToken(this);
        ApiClient.setAuthToken(null);
        allEvents.clear();
        adapter.setSections(null);
        binding.inputSearch.setText("");
        binding.inputFilterCategory.setText(getString(R.string.category_all), false);
        selectedCategoryFilter = getString(R.string.category_all);
        updateEmptyState(true);
        showMessage(getString(R.string.logout_success));
        awaitingAuth = false;
        ensureAuthenticated();
    }

    @Override
    public void onEdit(Event event) {
        showEventDialog(event);
    }

    @Override
    public void onDelete(Event event) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_event)
                .setMessage(getString(R.string.delete_event_prompt, event.getTitle()))
                .setPositiveButton(android.R.string.ok, (dialog, which) -> deleteEvent(event.getId()))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
