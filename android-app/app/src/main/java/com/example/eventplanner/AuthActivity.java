package com.example.eventplanner;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AuthActivity extends AppCompatActivity {

    private EditText emailInput;
    private EditText passwordInput;
    private ProgressBar progress;
    private Button loginButton;
    private Button registerButton;
    private AuthApi authApi;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_auth);

        emailInput = findViewById(R.id.input_email);
        passwordInput = findViewById(R.id.input_password);
        progress = findViewById(R.id.auth_progress);
        loginButton = findViewById(R.id.button_login);
        registerButton = findViewById(R.id.button_register);
        authApi = ApiClient.getAuthApi();

        loginButton.setOnClickListener(v -> submit(false));
        registerButton.setOnClickListener(v -> submit(true));
    }

    private void submit(boolean isRegister) {
        String email = emailInput.getText().toString().trim();
        String password = passwordInput.getText().toString().trim();

        if (!isValidEmail(email) || !isValidPassword(password)) {
            return;
        }

        setLoading(true);
        AuthRequest request = new AuthRequest(email, password);
        Call<AuthResponse> call = isRegister ? authApi.register(request) : authApi.login(request);
        call.enqueue(new Callback<AuthResponse>() {
            @Override
            public void onResponse(Call<AuthResponse> call, Response<AuthResponse> response) {
                setLoading(false);
                if (response.isSuccessful() && response.body() != null) {
                    String token = response.body().getToken();
                    SessionManager.saveToken(AuthActivity.this, token);
                    ApiClient.setAuthToken(token);
                    setResult(RESULT_OK);
                    finish();
                } else {
                    showMessage("Auth failed");
                }
            }

            @Override
            public void onFailure(Call<AuthResponse> call, Throwable t) {
                setLoading(false);
                showMessage("Network error: " + t.getMessage());
            }
        });
    }

    private boolean isValidEmail(String email) {
        if (TextUtils.isEmpty(email) || !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailInput.setError(getString(R.string.email_required));
            emailInput.requestFocus();
            return false;
        }
        emailInput.setError(null);
        return true;
    }

    private boolean isValidPassword(String password) {
        if (TextUtils.isEmpty(password) || password.length() < 6) {
            passwordInput.setError(getString(R.string.password_required));
            passwordInput.requestFocus();
            return false;
        }
        passwordInput.setError(null);
        return true;
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        loginButton.setEnabled(!loading);
        registerButton.setEnabled(!loading);
    }

    private void showMessage(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}

