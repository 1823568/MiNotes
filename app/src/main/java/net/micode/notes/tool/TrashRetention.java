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

package net.micode.notes.tool;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import net.micode.notes.data.Notes;
import net.micode.notes.data.Notes.NoteColumns;

import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * [新增功能] 回收站保留期与过期自动清理。
 *
 * <p>前几项维护把回收站从“只能逐条删除”做成“可以一键清空”，但清空仍是人手触发：
 * 用户忘了几十天前扔进去的便签还在占着数据库和磁盘。这个类负责按保留期把过期条目清掉。</p>
 *
 * <p>设计上有三点考虑：</p>
 * <ol>
 *   <li><b>不改表结构</b>：直接用 note 表已有的 PARENT_ID（回收站是 -3）与 MODIFIED_DATE 判定过期，
 *       不新增列，因此老数据不需要迁移；</li>
 *   <li><b>删除仍走 ContentProvider</b>：复用 {@link DataUtils#batchDeleteNotes}，
 *       data 表的级联删除与文件夹计数仍由数据库触发器维持，不额外做一致性处理；</li>
 *   <li><b>不阻塞界面</b>：查询与删除放到单线程执行器，结果用主线程 Handler 回传，
 *       避免在 onCreate 里做数据库 IO。</li>
 * </ol>
 */
public class TrashRetention {

    private static final String TAG = "TrashRetention";

    private static final String PREF_NAME = "trash_retention";

    private static final String KEY_DAYS = "retention_days";

    /** 保留期取值：0 表示不自动清理 */
    public static final int NEVER_CLEAN = 0;

    /** 默认保留 30 天 */
    public static final int DEFAULT_DAYS = 30;

    /** 设置项里提供的四档，按从短到长排列 */
    public static final int[] PRESET_DAYS = {
            NEVER_CLEAN, 7, 30, 90
    };

    private static final long MILLIS_PER_DAY = 24L * 60L * 60L * 1000L;

    /** 单线程即可：清理是幂等的，不需要并发 */
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    /** 清理结束回调，count 为删除条数，-1 表示删除失败 */
    public interface OnCleanFinishedListener {
        void onCleanFinished(int count);
    }

    private TrashRetention() {
    }

    public static int getRetentionDays(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return sp.getInt(KEY_DAYS, DEFAULT_DAYS);
    }

    public static void setRetentionDays(Context context, int days) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_DAYS, days)
                .apply();
    }

    /**
     * 在后台线程清理过期便签，完成后回主线程通知调用方。
     */
    public static void cleanExpiredAsync(final Context context,
            final OnCleanFinishedListener listener) {
        final Context appContext = context.getApplicationContext();
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                final int deleted = cleanExpired(appContext);
                if (listener != null) {
                    MAIN_HANDLER.post(new Runnable() {
                        @Override
                        public void run() {
                            listener.onCleanFinished(deleted);
                        }
                    });
                }
            }
        });
    }

    /**
     * 同步清理，返回删除的便签条数。
     *
     * <p>只处理 TYPE_NOTE：回收站里的便签 PARENT_ID 都是 ID_TRASH_FOLER，
     * 而被删文件夹内部的便签 PARENT_ID 指向那个文件夹，不应该被顺带清掉。</p>
     */
    public static int cleanExpired(Context context) {
        final int days = getRetentionDays(context);
        if (days == NEVER_CLEAN) {
            Log.d(TAG, "retention disabled, skip");
            return 0;
        }

        final long deadline = System.currentTimeMillis() - days * MILLIS_PER_DAY;
        final ContentResolver resolver = context.getContentResolver();
        final HashSet<Long> ids = new HashSet<Long>();

        Cursor cursor = null;
        try {
            cursor = resolver.query(Notes.CONTENT_NOTE_URI,
                    new String[] {
                        NoteColumns.ID
                    },
                    NoteColumns.PARENT_ID + "=? AND " + NoteColumns.TYPE + "=? AND "
                            + NoteColumns.MODIFIED_DATE + "<=?",
                    new String[] {
                            String.valueOf(Notes.ID_TRASH_FOLER),
                            String.valueOf(Notes.TYPE_NOTE),
                            String.valueOf(deadline)
                    },
                    null);
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    ids.add(cursor.getLong(0));
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "query expired notes failed", e);
            return -1;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }

        if (ids.isEmpty()) {
            return 0;
        }
        return DataUtils.batchDeleteNotes(resolver, ids) ? ids.size() : -1;
    }
}
