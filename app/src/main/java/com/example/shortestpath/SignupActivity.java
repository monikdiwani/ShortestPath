package com.example.shortestpath;

import androidx.appcompat.app.AppCompatActivity;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.auth.FirebaseAuth;

public class SignupActivity extends AppCompatActivity {

    private EditText etNameSignup, etEmailSignup, etPasswordSignup, etConfirmPasswordSignup;
    private Button btnSignup;
    private TextView tvGoToLogin;
    private FirebaseAuth mAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_signup);

        mAuth = FirebaseAuth.getInstance();

        etNameSignup = findViewById(R.id.etNameSignup);
        etEmailSignup = findViewById(R.id.etEmailSignup);
        etPasswordSignup = findViewById(R.id.etPasswordSignup);
        etConfirmPasswordSignup = findViewById(R.id.etConfirmPasswordSignup);
        btnSignup = findViewById(R.id.btnSignup);
        tvGoToLogin = findViewById(R.id.tvGoToLogin);

        btnSignup.setOnClickListener(v -> createAccount());
        tvGoToLogin.setOnClickListener(v -> finish());
    }

    private void createAccount() {
        String name = etNameSignup.getText().toString().trim();
        String email = etEmailSignup.getText().toString().trim();
        String password = etPasswordSignup.getText().toString().trim();
        String confirm = etConfirmPasswordSignup.getText().toString().trim();

        if (TextUtils.isEmpty(name)) {
            etNameSignup.setError("Enter name");
            return;
        }
        if (TextUtils.isEmpty(email)) {
            etEmailSignup.setError("Enter email");
            return;
        }
        if (TextUtils.isEmpty(password)) {
            etPasswordSignup.setError("Enter password");
            return;
        }
        if (!password.equals(confirm)) {
            etConfirmPasswordSignup.setError("Passwords do not match");
            return;
        }
        if (password.length() < 6) {
            etPasswordSignup.setError("At least 6 characters");
            return;
        }

        mAuth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        Toast.makeText(SignupActivity.this, "Account created", Toast.LENGTH_SHORT).show();
                        startActivity(new Intent(SignupActivity.this, MainActivity.class));
                        finish();
                    } else {
                        Toast.makeText(SignupActivity.this, "Failed: " +
                                task.getException().getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
    }
}
