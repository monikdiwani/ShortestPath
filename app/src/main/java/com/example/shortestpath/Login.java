package com.example.shortestpath;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;

public class Login extends AppCompatActivity {

    EditText emailInput, passwordInput;
    Button btnStartNav;
    TextView forgotPassword, signUpText;
    FirebaseAuth firebaseAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        firebaseAuth = FirebaseAuth.getInstance();

        emailInput = findViewById(R.id.emailInput);
        passwordInput = findViewById(R.id.editTextTextPassword);
        btnStartNav = findViewById(R.id.btnStartNav);
        forgotPassword = findViewById(R.id.forgot);
        signUpText = findViewById(R.id.textView4);

        btnStartNav.setOnClickListener(v -> userLogin());
        signUpText.setOnClickListener(v -> {
            startActivity(new Intent(Login.this, SignUp.class));
            finish();
        });

        // Forgot Password
        forgotPassword.setOnClickListener(v -> {
            // Redirect to ForgotPassword activity
            startActivity(new Intent(Login.this, ForgotPassword.class));
        });

    }

    private void userLogin() {
        String email = emailInput.getText().toString().trim();
        String password = passwordInput.getText().toString().trim();

        if (email.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, "Please fill all fields", Toast.LENGTH_SHORT).show();
            return;
        }

        btnStartNav.setEnabled(false);
        btnStartNav.setText("Logging in...");

        firebaseAuth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(task -> {

                    btnStartNav.setEnabled(true);
                    btnStartNav.setText("Login");

                    if (task.isSuccessful()) {
                        Toast.makeText(this, "Logged in Successfully", Toast.LENGTH_SHORT).show();
                        startActivity(new Intent(Login.this, inputPage.class)); // redirect to dashboard
                        finish();
                    } else {
                        Toast.makeText(this, task.getException().getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
    }


}
