/*
 * SPDX-FileCopyrightText: 2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glyph;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.IPackageDeleteObserver;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.PatternMatcher;
import android.util.Log;

/**
 * Uninstalls Nothing X whenever it turns up.
 *
 * The build reports a Nothing A069, so Play installs Nothing's companion app
 * again after every update. The ROM cannot stop Play from offering it, so this
 * takes it off again: once at start, for an install made while this process was
 * down, and then on every install for any user.
 *
 * It lives here only because this process is persistent and runs as system, the
 * one uid PackageManager lets uninstall without asking. It has nothing to do
 * with the strip.
 */
final class NothingXRemover {
    private static final String TAG = "Glyph";

    private static final String PACKAGE = "com.nothing.smartcenter";

    private final Context mContext;
    private final Handler mHandler;
    private final PackageManager mPackageManager;

    private final BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            final Uri data = intent.getData();
            if (data != null && PACKAGE.equals(data.getSchemeSpecificPart())) {
                remove();
            }
        }
    };

    private final IPackageDeleteObserver mObserver = new IPackageDeleteObserver.Stub() {
        @Override
        public void packageDeleted(String packageName, int returnCode) {
            if (returnCode == PackageManager.DELETE_SUCCEEDED) {
                Log.i(TAG, "Removed " + packageName);
            } else {
                Log.w(TAG, "Could not remove " + packageName + ": " + returnCode);
            }
        }
    };

    NothingXRemover(Context context, Handler handler) {
        mContext = context;
        mHandler = handler;
        mPackageManager = context.getPackageManager();
    }

    void register() {
        // Anything thrown here would take every indicator down with it.
        try {
            final IntentFilter filter = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
            filter.addDataScheme("package");
            filter.addDataSchemeSpecificPart(PACKAGE, PatternMatcher.PATTERN_LITERAL);
            mContext.registerReceiverForAllUsers(mReceiver, filter, null, mHandler);
            if (isInstalled()) {
                remove();
            }
        } catch (RuntimeException e) {
            Log.e(TAG, "Could not watch for " + PACKAGE, e);
        }
    }

    private boolean isInstalled() {
        try {
            mPackageManager.getPackageInfo(PACKAGE, PackageManager.MATCH_ANY_USER);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void remove() {
        try {
            mPackageManager.deletePackage(PACKAGE, mObserver, PackageManager.DELETE_ALL_USERS);
        } catch (RuntimeException e) {
            Log.e(TAG, "Could not remove " + PACKAGE, e);
        }
    }
}
