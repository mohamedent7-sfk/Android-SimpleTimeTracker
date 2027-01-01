package com.mohamed.monotes;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** "Save to MoNotes" in the share sheet and the text selection menu. */
public class SaveActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        CharSequence s = getIntent().getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
        if (s == null) s = getIntent().getCharSequenceExtra(Intent.EXTRA_TEXT);
        if (s != null && s.length() > 0) {
            Store.Note n = Store.create();
            n.body = s.toString();
            String subject = getIntent().getStringExtra(Intent.EXTRA_SUBJECT);
            if (subject != null) n.title = subject;
            Store.save(this, n);
            Ui.toast(this, "Saved to MoNotes");
        }
        finish();
    }
}
