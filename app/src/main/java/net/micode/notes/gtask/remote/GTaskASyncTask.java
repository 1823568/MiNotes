/*
 * [代码标注] 本文件由小组逐方法添加中文注释，用于说明同步任务的线程模型与通知策略。
 * 原文件路径：GTaskASyncTask.java
 */

/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.micode.notes.gtask.remote;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.AsyncTask;

import net.micode.notes.R;
import net.micode.notes.ui.NotesListActivity;
import net.micode.notes.ui.NotesPreferenceActivity;


/**
 * 同步任务：把耗时的 GTaskManager.sync() 放到后台线程，并在通知栏展示进度。
 *
 * <p>标注说明：本类是 AsyncTask 的典型用法——doInBackground 只做阻塞工作，
 * onProgressUpdate 更新通知栏并转发广播，onPostExecute 按结果码给出成功/失败提示。
 * 它是 Service 与 GTaskManager 之间的薄适配层，不包含同步算法本身。</p>
 */
public class GTaskASyncTask extends AsyncTask<Void, String, Integer> {

    private static int GTASK_SYNC_NOTIFICATION_ID = 5234235;

    public interface OnCompleteListener {
        void onComplete();
    }

    private Context mContext;

    private NotificationManager mNotifiManager;

    private GTaskManager mTaskManager;

    private OnCompleteListener mOnCompleteListener;

    // 标注：构造时缓存通知管理器与 GTaskManager 单例；context 可能是 Service 也可能是 Activity。
    public GTaskASyncTask(Context context, OnCompleteListener listener) {
        mContext = context;
        mOnCompleteListener = listener;
        mNotifiManager = (NotificationManager) mContext
                .getSystemService(Context.NOTIFICATION_SERVICE);
        mTaskManager = GTaskManager.getInstance();
    }

    // 标注：取消请求直接透传给 GTaskManager，由它在同步循环中检查取消标志。
    public void cancelSync() {
        mTaskManager.cancelSync();
    }

    // 标注：供 GTaskManager 在同步过程中回调，把进度字符串投递到 AsyncTask 的进度队列（方法名沿用原拼写）。
    public void publishProgess(String message) {
        publishProgress(new String[] {
            message
        });
    }

//    private void showNotification(int tickerId, String content) {
//        Notification notification = new Notification(R.drawable.notification, mContext
//                .getString(tickerId), System.currentTimeMillis());
//        notification.defaults = Notification.DEFAULT_LIGHTS;
//        notification.flags = Notification.FLAG_AUTO_CANCEL;
//        PendingIntent pendingIntent;
//        if (tickerId != R.string.ticker_success) {
//            pendingIntent = PendingIntent.getActivity(mContext, 0, new Intent(mContext,
//                    NotesPreferenceActivity.class), 0);
//
//        } else {
//            pendingIntent = PendingIntent.getActivity(mContext, 0, new Intent(mContext,
//                    NotesListActivity.class), 0);
//        }
//        notification.setLatestEventInfo(mContext, mContext.getString(R.string.app_name), content,
//                pendingIntent);
//        mNotifiManager.notify(GTASK_SYNC_NOTIFICATION_ID, notification);
//    }
    // 标注：用 Notification.Builder 组装常驻通知；成功时点通知进便签列表，否则进同步设置页；PendingIntent 必须带 FLAG_IMMUTABLE（Android 12+ 强制要求）。
    private void showNotification(int tickerId, String content) {
        PendingIntent pendingIntent;
        // 标注：成功与失败的点击目标不同——成功进便签列表，失败进同步设置。
        if (tickerId != R.string.ticker_success) {
            pendingIntent = PendingIntent.getActivity(mContext, 0, new Intent(mContext,
                    NotesPreferenceActivity.class), PendingIntent.FLAG_IMMUTABLE);
        } else {
            pendingIntent = PendingIntent.getActivity(mContext, 0, new Intent(mContext,
                    NotesListActivity.class), PendingIntent.FLAG_IMMUTABLE);
        }
        Notification.Builder builder = new Notification.Builder(mContext)
                .setAutoCancel(true)
                .setContentTitle(mContext.getString(R.string.app_name))
                .setContentText(content)
                .setContentIntent(pendingIntent)
                .setWhen(System.currentTimeMillis())
                .setOngoing(true);
        Notification notification=builder.getNotification();
        mNotifiManager.notify(GTASK_SYNC_NOTIFICATION_ID, notification);
    }
    @Override
    // 标注：后台线程入口：先发“正在登录某账户”的进度，再执行真正的同步并返回结果码。
    protected Integer doInBackground(Void... unused) {
        publishProgess(mContext.getString(R.string.sync_progress_login, NotesPreferenceActivity
                .getSyncAccountName(mContext)));
        return mTaskManager.sync(mContext, this);
    }

    @Override
    // 标注：主线程更新通知栏；若宿主是 Service，顺便广播进度给界面。
    protected void onProgressUpdate(String... progress) {
        showNotification(R.string.ticker_syncing, progress[0]);
        if (mContext instanceof GTaskSyncService) {
            ((GTaskSyncService) mContext).sendBroadcast(progress[0]);
        }
    }

    @Override
    // 标注：按成功/网络错误/内部错误/已取消四种结果分别提示，成功后记录最后同步时间。
    protected void onPostExecute(Integer result) {
        if (result == GTaskManager.STATE_SUCCESS) {
            showNotification(R.string.ticker_success, mContext.getString(
                    R.string.success_sync_account, mTaskManager.getSyncAccount()));
            NotesPreferenceActivity.setLastSyncTime(mContext, System.currentTimeMillis());
        } else if (result == GTaskManager.STATE_NETWORK_ERROR) {
            showNotification(R.string.ticker_fail, mContext.getString(R.string.error_sync_network));
        } else if (result == GTaskManager.STATE_INTERNAL_ERROR) {
            showNotification(R.string.ticker_fail, mContext.getString(R.string.error_sync_internal));
        } else if (result == GTaskManager.STATE_SYNC_CANCELLED) {
            showNotification(R.string.ticker_cancel, mContext
                    .getString(R.string.error_sync_cancelled));
        }
        // 标注：完成回调另起线程执行，避免在 onPostExecute 里做耗时清理。
        if (mOnCompleteListener != null) {
            new Thread(new Runnable() {

                public void run() {
                    mOnCompleteListener.onComplete();
                }
            }).start();
        }
    }
}
