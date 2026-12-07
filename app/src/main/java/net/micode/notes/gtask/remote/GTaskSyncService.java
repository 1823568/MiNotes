/*
 * [代码标注] 本文件由小组逐方法添加中文注释，用于说明同步服务的职责与启动方式。
 * 原文件路径：GTaskSyncService.java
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

import android.app.Activity;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.IBinder;

/**
 * 同步服务：把“开始/取消同步”的请求转交给后台任务执行。
 *
 * <p>标注说明：Service 本身不参与同步计算，只做三件事——接收 Intent 动作、
 * 维护唯一的 mSyncTask 实例、把进度通过广播回传给界面。真正的同步算法在
 * GTaskManager，线程调度在 GTaskASyncTask，本类只是它们的生命周期宿主。</p>
 */
public class GTaskSyncService extends Service {
    public final static String ACTION_STRING_NAME = "sync_action_type";

    public final static int ACTION_START_SYNC = 0;

    public final static int ACTION_CANCEL_SYNC = 1;

    public final static int ACTION_INVALID = 2;

    public final static String GTASK_SERVICE_BROADCAST_NAME = "net.micode.notes.gtask.remote.gtask_sync_service";

    public final static String GTASK_SERVICE_BROADCAST_IS_SYNCING = "isSyncing";

    public final static String GTASK_SERVICE_BROADCAST_PROGRESS_MSG = "progressMsg";

    private static GTaskASyncTask mSyncTask = null;

    private static String mSyncProgress = "";

    // 标注：懒创建唯一的同步任务；完成时先清引用、再广播、最后 stopSelf，保证下次能重建。
    private void startSync() {
        // 标注：同一时刻只允许一个同步任务，避免重复登录和重复写库。
        if (mSyncTask == null) {
            mSyncTask = new GTaskASyncTask(this, new GTaskASyncTask.OnCompleteListener() {
                public void onComplete() {
                    mSyncTask = null;
                    sendBroadcast("");
                    stopSelf();
                }
            });
            sendBroadcast("");
            mSyncTask.execute();
        }
    }

    // 标注：这里只发出取消请求，真正的中断由 GTaskManager 在同步循环的检查点响应。
    private void cancelSync() {
        if (mSyncTask != null) {
            mSyncTask.cancelSync();
        }
    }

    @Override
    // 标注：Service 重建时清空静态引用，避免残留已失效的任务对象。
    public void onCreate() {
        mSyncTask = null;
    }

    @Override
    // 标注：所有同步请求都靠 Intent 的 sync_action_type 区分；返回 START_STICKY 以便被杀后重建。
    public int onStartCommand(Intent intent, int flags, int startId) {
        Bundle bundle = intent.getExtras();
        if (bundle != null && bundle.containsKey(ACTION_STRING_NAME)) {
            switch (bundle.getInt(ACTION_STRING_NAME, ACTION_INVALID)) {
                case ACTION_START_SYNC:
                    startSync();
                    break;
                case ACTION_CANCEL_SYNC:
                    cancelSync();
                    break;
                default:
                    break;
            }
            return START_STICKY;
        }
        return super.onStartCommand(intent, flags, startId);
    }

    @Override
    // 标注：内存紧张时主动取消同步，优先保住前台界面。
    public void onLowMemory() {
        if (mSyncTask != null) {
            mSyncTask.cancelSync();
        }
    }

    // 标注：只支持 startService 方式，不提供绑定通信。
    public IBinder onBind(Intent intent) {
        return null;
    }

    // 标注：把“是否同步中 + 进度文案”广播给界面，同时缓存供静态查询使用。
    public void sendBroadcast(String msg) {
        mSyncProgress = msg;
        Intent intent = new Intent(GTASK_SERVICE_BROADCAST_NAME);
        intent.putExtra(GTASK_SERVICE_BROADCAST_IS_SYNCING, mSyncTask != null);
        intent.putExtra(GTASK_SERVICE_BROADCAST_PROGRESS_MSG, msg);
        sendBroadcast(intent);
    }

    // 标注：静态入口：先把 Activity 上下文交给 GTaskManager（弹账户/错误对话框要用），再启动 Service。
    public static void startSync(Activity activity) {
        GTaskManager.getInstance().setActivityContext(activity);
        Intent intent = new Intent(activity, GTaskSyncService.class);
        intent.putExtra(GTaskSyncService.ACTION_STRING_NAME, GTaskSyncService.ACTION_START_SYNC);
        activity.startService(intent);
    }

    // 标注：静态入口，构造一条“取消同步”的 Intent。
    public static void cancelSync(Context context) {
        Intent intent = new Intent(context, GTaskSyncService.class);
        intent.putExtra(GTaskSyncService.ACTION_STRING_NAME, GTaskSyncService.ACTION_CANCEL_SYNC);
        context.startService(intent);
    }

    // 标注：以静态 mSyncTask 是否存在判断同步状态，供菜单标题在“同步/取消同步”间切换。
    public static boolean isSyncing() {
        return mSyncTask != null;
    }

    // 标注：返回最近一次广播的进度文案，界面重建后可以恢复显示。
    public static String getProgressString() {
        return mSyncProgress;
    }
}
