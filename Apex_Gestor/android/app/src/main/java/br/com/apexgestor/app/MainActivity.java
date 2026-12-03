package br.com.apexgestor.app;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        registerPlugin(ApexSecureStoragePlugin.class);
        super.onCreate(savedInstanceState);
    }
}
