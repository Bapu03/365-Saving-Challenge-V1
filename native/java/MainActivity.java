package com.bapu.saving365;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onPause() {
        super.onPause();
        // Refresh the home-screen widget whenever the user leaves the app.
        SavingWidget.refreshAll(this);
    }
}
