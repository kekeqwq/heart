// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.kekeqwq.heart;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.ContextThemeWrapper;
import android.view.Window;

/** Starts the overlay, then shows About. */
public class LaunchActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        final String apk = getPackageCodePath();
        new Thread(new Runnable() {
            public void run() { Root.inject(apk); }
        }, "heart-root").start();

        String ver = "1.4";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) { }

        String msg = "Heart 已启动。\n\n"
                + "版本    " + ver + "\n"
                + "日期    2026-08-27\n"
                + "作者    kekeqwq\n"
                + "许可    GNU GPL v3 或更新版本\n"
                + "包名    io.github.kekeqwq.heart\n\n"
                + "用法\n"
                + "· 点爱心展开：返回 ‹  主页 □  清后台 ×\n"
                + "· × 杀掉除桌面和 Heart 外的全部应用并回桌面\n"
                + "· 系统 Toast 提示关闭个数，片刻后消失\n"
                + "· 点屏幕其他位置收回\n"
                + "· 拖动爱心挪位置\n"
                + "· 开机由 Magisk / KSU 以 root 自启\n\n"
                + "关闭本页后爱心留在屏幕上。";

        AlertDialog d = new AlertDialog.Builder(
                new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Light_Dialog))
                .setTitle("关于 Heart")
                .setMessage(msg)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface di, int w) { finish(); }
                })
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    public void onCancel(DialogInterface di) { finish(); }
                })
                .create();
        try {
            Window w = d.getWindow();
            if (w != null) {
                w.setWindowAnimations(0);
                w.setDimAmount(0f);
            }
        } catch (Exception ignored) { }
        d.show();
    }
}
