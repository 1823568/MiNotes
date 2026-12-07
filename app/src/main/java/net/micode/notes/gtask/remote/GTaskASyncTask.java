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
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import net.micode.notes.R;
import net.micode.notes.ui.NotesListActivity;
import net.micode.notes.ui.NotesPreferenceActivity;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * [缺陷修复] 同步任务执行器。
 *
 * <p>原实现继承 {@link android.os.AsyncTask}，该类自 Android 11（API 30）起被标记为
 * deprecated，且其静态线程池在不同 API 版本上行为不一致。这里改为“单线程
 * {@link ExecutorService} 跑后台任务 + 主线程 {@link Handler} 回调界面”的等价实现，
 * 对外暴露的方法签名保持不变，因此 {@link GTaskSyncService} 与 {@link GTaskManager} 无需改动。
 *
 * <p>同时补上 Android 8.0（API 26）起必需的通知渠道：原实现直接发送没有渠道的通知，
 * 在没有渠道的设备上会被系统丢弃，同步进度完全不可见。
 */
public class GTaskASyncTask implements Runnable {

    private static final String TAG = "GTaskASyncTask";

    private static final int GTASK_SYNC_NOTIFICATION_ID = 5234235;

    /** 通知渠道 id：仅承载“同步进度”这一类通知 */
    private static final String SYNC_CHANNEL_ID = "gtask_sync";

    private static final String SYNC_CHANNEL_NAME = "便签云同步";

    /** 同步完成（成功/失败/取消）后的回调，由调用方决定是否停止 Service */
    public interface OnCompleteListener {
        void onComplete();
    }

    private final Context mContext;

    private final NotificationManager mNotifiManager;

    private final GTaskManager mTaskManager;

    private final OnCompleteListener mOnCompleteListener;

    /** 后台执行线程：单线程即可，保证同一时刻只有一次同步在跑 */
    private final ExecutorService mExecutor = Executors.newSingleThreadExecutor();

    /** 主线程 Handler：通知与广播都必须在主线程发出 */
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());

    /** 是否已经结束，防止 cancel 与 onComplete 并发时重复回调 */
    private final AtomicBoolean mFinished = new AtomicBoolean(false);

    public GTaskASyncTask(Context context, OnCompleteListener listener) {
        mContext = context;
        mOnCompleteListener = listener;
        mNotifiManager = (NotificationManager) mContext
                .getSystemService(Context.NOTIFICATION_SERVICE);
        mTaskManager = GTaskManager.getInstance();
    }

    /**
     * 启动同步。等价于原 {@code AsyncTask#execute()}，由 {@link GTaskSyncService} 调用。
     */
    public void execute() {
        ensureChannel();
        mExecutor.execute(this);
    }

    public void cancelSync() {
        mTaskManager.cancelSync();
    }

    /**
     * 上报进度。等价于原 {@code AsyncTask#publishProgress}：
     * 后台线程调用后切回主线程刷新通知栏并广播给界面。
     */
    public void publishProgess(String message) {
        if (message == null) {
            return;
        }
        final String progress = message;
        mMainHandler.post(new Runnable() {
            @Override
            public void run() {
                showNotification(R.string.ticker_syncing, progress);
                if (mContext instanceof GTaskSyncService) {
                    ((GTaskSyncService) mContext).sendBroadcast(progress);
                }
            }
        });
    }

    /**
     * 后台线程主体，等价于原 {@code doInBackground}。
     */
    @Override
    public void run() {
        publishProgess(mContext.getString(R.string.sync_progress_login,
                NotesPreferenceActivity.getSyncAccountName(mContext)));
        final int result = mTaskManager.sync(mContext, this);
        mMainHandler.post(new Runnable() {
            @Override
            public void run() {
                onSyncFinished(result);
            }
        });
    }

    /**
     * 同步结束处理，等价于原 {@code onPostExecute}。
     */
    private void onSyncFinished(int result) {
        if (result == GTaskManager.STATE_SUCCESS) {
            showNotification(R.string.ticker_success, mContext.getString(
                    R.string.success_sync_account, mTaskManager.getSyncAccount()));
            NotesPreferenceActivity.setLastSyncTime(mContext, System.currentTimeMillis());
        } else if (result == GTaskManager.STATE_NETWORK_ERROR) {
            showNotification(R.string.ticker_fail, mContext.getString(R.string.error_sync_network));
        } else if (result == GTaskManager.STATE_INTERNAL_ERROR) {
            showNotification(R.string.ticker_fail, mContext.getString(R.string.error_sync_internal));
        } else if (result == GTaskManager.STATE_SYNC_CANCELLED) {
            showNotification(R.string.ticker_cancel, mContext.getString(R.string.error_sync_cancelled));
        }

        if (!mFinished.compareAndSet(false, true)) {
            return;
        }
        // 收尾：释放线程，避免 Service 反复启动时线程累积
        mExecutor.shutdown();
        if (mOnCompleteListener != null) {
            // 与原实现一致：回调放在另起的线程里，避免调用方在回调中做耗时操作阻塞主线程
            new Thread(new Runnable() {
                @Override
                public void run() {
                    mOnCompleteListener.onComplete();
                }
            }).start();
        }
    }

    /**
     * [缺陷修复] 兼容 Android 8.0+：通知必须归属一个渠道，否则不会展示。
     */
    private void ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(SYNC_CHANNEL_ID, SYNC_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        mNotifiManager.createNotificationChannel(channel);
    }

    private void showNotification(int tickerId, String content) {
        PendingIntent pendingIntent;
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        if (tickerId != R.string.ticker_success) {
            pendingIntent = PendingIntent.getActivity(mContext, 0,
                    new Intent(mContext, NotesPreferenceActivity.class), flags);
        } else {
            pendingIntent = PendingIntent.getActivity(mContext, 0,
                    new Intent(mContext, NotesListActivity.class), flags);
        }

        Notification.Builder builder = new Notification.Builder(mContext)
                .setSmallIcon(R.drawable.notification)
                .setAutoCancel(true)
                .setContentTitle(mContext.getString(R.string.app_name))
                .setContentText(content)
                .setContentIntent(pendingIntent)
                .setWhen(System.currentTimeMillis())
                .setOngoing(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setChannelId(SYNC_CHANNEL_ID);
        }
        mNotifiManager.notify(GTASK_SYNC_NOTIFICATION_ID, builder.build());
    }
}
