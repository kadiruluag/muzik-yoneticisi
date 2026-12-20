package com.muzikyoneticisi;

import android.content.Context;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.AutoCompleteTextView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Etiketli metin alanı. */
public class Field extends LinearLayout {
    public final EditText edit;
    private final TextView label;
    private Runnable onChange;

    public Field(Context c, String labelText, boolean multiline, String[] suggestions) {
        super(c);
        setOrientation(VERTICAL);
        label = Theme.text(c, labelText, 11, Theme.TEXT2, true);
        label.setPadding(Theme.dp(4), 0, 0, Theme.dp(5));
        addView(label);
        if (suggestions != null) {
            AutoCompleteTextView ac = new AutoCompleteTextView(c);
            ac.setAdapter(new ArrayAdapter<String>(c, android.R.layout.simple_dropdown_item_1line, suggestions) {
                @Override public android.view.View getView(int pos, android.view.View cv, android.view.ViewGroup parent) {
                    android.view.View v = super.getView(pos, cv, parent);
                    if (v instanceof TextView) ((TextView) v).setTextColor(Theme.TEXT);
                    return v;
                }
            });
            ac.setThreshold(1);
            ac.setDropDownBackgroundDrawable(Theme.rounded(Theme.SURFACE3, 12));
            edit = ac;
        } else {
            edit = new EditText(c);
        }
        edit.setTextColor(Theme.TEXT);
        edit.setHintTextColor(Theme.TEXT3);
        edit.setTextSize(15);
        edit.setBackground(Theme.outline(Theme.SURFACE2, 0x00000000, 12));
        edit.setPadding(Theme.dp(13), Theme.dp(11), Theme.dp(13), Theme.dp(11));
        if (multiline) {
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            edit.setMinLines(3);
            edit.setMaxLines(8);
            edit.setGravity(Gravity.TOP | Gravity.START);
        } else {
            edit.setSingleLine(true);
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        }
        edit.setOnFocusChangeListener((v, f) ->
                edit.setBackground(Theme.outline(Theme.SURFACE2, f ? Theme.ACCENT : 0x00000000, 12)));
        edit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c2) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c2) { }
            @Override public void afterTextChanged(Editable e) { if (onChange != null) onChange.run(); }
        });
        addView(edit, new LayoutParams(-1, -2));
    }

    public Field onChange(Runnable r) { onChange = r; return this; }
    public String text() { return edit.getText().toString(); }
    public void set(String s) { edit.setText(s == null ? "" : s); }
    public void numeric() { edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS); }
}
