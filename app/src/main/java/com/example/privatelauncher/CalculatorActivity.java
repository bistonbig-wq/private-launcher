package com.example.privatelauncher;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CalculatorActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView display;
    private boolean freshInput = true;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(16, 24, 16, 16);

        display = new TextView(this);
        display.setText("0");
        display.setTextSize(32);
        display.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        display.setPadding(12, 12, 12, 12);
        page.addView(display, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        String[][] keys = {
                {"7", "8", "9", "÷"},
                {"4", "5", "6", "×"},
                {"1", "2", "3", "−"},
                {"C", "0", "⌫", "+"},
                {"="}
        };
        for (String[] rowKeys : keys) {
            LinearLayout row = new LinearLayout(this);
            for (String key : rowKeys) {
                Button button = new Button(this);
                button.setText(key);
                button.setOnClickListener(view -> press(key));
                row.addView(button, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            }
            page.addView(row);
        }
        MainActivity.applySystemBarInsets(page);
        setContentView(page);
    }

    private void press(String key) {
        String current = display.getText().toString();
        if (key.equals("C")) {
            display.setText("0");
            freshInput = true;
        } else if (key.equals("⌫")) {
            display.setText(current.length() <= 1 ? "0" : current.substring(0, current.length() - 1));
        } else if (key.equals("=")) {
            checkPinOrCalculate(current);
        } else {
            display.setText(freshInput ? key : current + key);
            freshInput = false;
        }
    }

    private void checkPinOrCalculate(String input) {
        char[] pin = input.toCharArray();
        worker.execute(() -> {
            try {
                if (PinStore.verify(this, pin)) {
                    runOnUiThread(() -> {
                        display.setText("0");
                        freshInput = true;
                        Intent intent = new Intent(this, HiddenAppsActivity.class);
                        intent.putExtra(HiddenAppsActivity.EXTRA_UNLOCKED, true);
                        startActivity(intent);
                    });
                    return;
                }
                String result = calculate(input);
                runOnUiThread(() -> {
                    display.setText(result);
                    freshInput = true;
                });
            } catch (GeneralSecurityException | IllegalArgumentException | ArithmeticException error) {
                runOnUiThread(() -> Toast.makeText(this, "Invalid calculation", Toast.LENGTH_SHORT).show());
            } finally {
                Arrays.fill(pin, '\0');
            }
        });
    }

    private String calculate(String expression) {
        String normalized = expression.replace('×', '*').replace('÷', '/').replace('−', '-');
        int operator = -1;
        for (int i = 1; i < normalized.length(); i++) {
            char character = normalized.charAt(i);
            if (character == '+' || character == '-' || character == '*' || character == '/') {
                operator = i;
                break;
            }
        }
        if (operator < 0) {
            return normalized;
        }
        double left = Double.parseDouble(normalized.substring(0, operator));
        double right = Double.parseDouble(normalized.substring(operator + 1));
        char operation = normalized.charAt(operator);
        double answer;
        switch (operation) {
            case '+': answer = left + right; break;
            case '-': answer = left - right; break;
            case '*': answer = left * right; break;
            case '/':
                if (right == 0) throw new ArithmeticException("Division by zero");
                answer = left / right;
                break;
            default: throw new IllegalArgumentException("Unknown operation");
        }
        if (!Double.isFinite(answer)) {
            throw new ArithmeticException("Invalid result");
        }
        return answer == Math.rint(answer)
                ? Long.toString((long) answer)
                : Double.toString(answer);
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }
}
