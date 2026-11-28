/*
 * Copyright (C) 2020 The ConquerOS Project
 * SPDX-FileCopyrightText: 2026 Fakhri Adi Saputra
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settings.deviceinfo.aboutphone;

import android.app.settings.SettingsEnums;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.net.wifi.SoftApConfiguration;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.provider.SearchIndexableResource;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.android.settings.deviceinfo.BuildNumberPreferenceController;
import com.android.settings.deviceinfo.DeviceNamePreferenceController;
import com.android.settings.deviceinfo.firmwareversion.SecurityDialogFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.Indexable;
import com.android.settingslib.search.SearchIndexable;

import java.util.ArrayList;
import java.util.List;

@SearchIndexable
public class AboutDevice extends SettingsPreferenceFragment
        implements DeviceNamePreferenceController.DeviceNamePreferenceHost {

    private static final String KEY_BUILD_NUMBER = "build_number";

    private BuildNumberPreferenceController mBuildNumberPreferenceController;
    private Preference mBuildNumberProxy;
    private final AboutDeviceRefreshState mRefreshState = new AboutDeviceRefreshState();
    private String mPendingDeviceName;

    @Override
    public void onAttach(Context context) {
        super.onAttach(context);
        mBuildNumberPreferenceController =
                new BuildNumberPreferenceController(context, KEY_BUILD_NUMBER);
        mBuildNumberPreferenceController.setHost(this);
        getSettingsLifecycle().addObserver(mBuildNumberPreferenceController);
        mBuildNumberProxy = new Preference(context);
        mBuildNumberProxy.setKey(KEY_BUILD_NUMBER);
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        // Rendered in Jetpack Compose via onCreateView.
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getActivity() != null) {
            getActivity().setTitle(R.string.about_settings);
        }
    }

    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        return AboutDeviceScreenKt.createAboutDeviceComposeView(
                requireContext(),
                mRefreshState,
                new AboutDeviceActions() {
                    @Override
                    public void onRequestRenameDevice(@NonNull String newName) {
                        showDeviceNameWarningDialog(newName);
                    }

                    @Override
                    public void onSecurityPatchClick() {
                        SecurityDialogFragment.show(getChildFragmentManager());
                    }

                    @Override
                    public void onBuildNumberClick() {
                        if (mBuildNumberPreferenceController != null && mBuildNumberProxy != null) {
                            mBuildNumberPreferenceController.handlePreferenceTreeClick(
                                    mBuildNumberProxy);
                        }
                    }
                });
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.DIALOG_FIRMWARE_VERSION;
    }

    @Override
    public void showDeviceNameWarningDialog(String deviceName) {
        mPendingDeviceName = deviceName;
        DeviceNameWarningDialog.show(this);
    }

    public void onSetDeviceNameConfirm(boolean confirm) {
        if (confirm && mPendingDeviceName != null) {
            final Context context = getContext();
            if (context != null) {
                final String deviceName = mPendingDeviceName;
                Settings.Global.putString(
                        context.getContentResolver(),
                        Settings.Global.DEVICE_NAME,
                        deviceName);
                final BluetoothAdapter bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
                if (bluetoothAdapter != null) {
                    bluetoothAdapter.setName(
                            DeviceNamePreferenceController.getFilteredBluetoothString(deviceName));
                }
                final WifiManager wifiManager =
                        (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
                if (wifiManager != null) {
                    final SoftApConfiguration config = wifiManager.getSoftApConfiguration();
                    wifiManager.setSoftApConfiguration(
                            new SoftApConfiguration.Builder(config).setSsid(deviceName).build());
                }
            }
        }
        mPendingDeviceName = null;
        mRefreshState.notifyChanged();
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (mBuildNumberPreferenceController != null
                && mBuildNumberPreferenceController.onActivityResult(
                        requestCode, resultCode, data)) {
            mRefreshState.notifyChanged();
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    public static final Indexable.SearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider() {
                @Override
                public List<SearchIndexableResource> getXmlResourcesToIndex(
                        Context context, boolean enabled) {
                    final ArrayList<SearchIndexableResource> result = new ArrayList<>();
                    final SearchIndexableResource sir = new SearchIndexableResource(context);
                    sir.xmlResId = R.xml.derpfest_about_device;
                    result.add(sir);
                    return result;
                }
            };
}
