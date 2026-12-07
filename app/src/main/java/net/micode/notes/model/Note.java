/*
 * [代码标注] 本文件由小组逐方法添加中文注释，用于说明便签差异的缓存与提交。
 * 原文件路径：Note.java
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

package net.micode.notes.model;
import android.content.ContentProviderOperation;
import android.content.ContentProviderResult;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.OperationApplicationException;
import android.net.Uri;
import android.os.RemoteException;
import android.util.Log;

import net.micode.notes.data.Notes;
import net.micode.notes.data.Notes.CallNote;
import net.micode.notes.data.Notes.DataColumns;
import net.micode.notes.data.Notes.NoteColumns;
import net.micode.notes.data.Notes.TextNote;

import java.util.ArrayList;


/**
 * 一条便签的“待提交差异”：note 表字段 + 三类 data 行（正文、通话、音频）。
 *
 * <p>标注说明：界面改便签时并不立即写库，而是把变化攒在 mNoteDiffValues 和
 * NoteData 的三组 ContentValues 里；调用 syncNote 时才一次性提交。这样一次保存
 * 只有一次 note 更新 + 一次 data 批量操作，也天然满足“只传播变化”的同步要求。</p>
 */
public class Note {
    private ContentValues mNoteDiffValues;
    private NoteData mNoteData;
    private static final String TAG = "Note";
    /**
     * Create a new note id for adding a new note to databases
     */
    // 标注：先插一条空 note 拿到自增 id，作为新便签的占位记录（后续保存直接 update）。
    public static synchronized long getNewNoteId(Context context, long folderId) {
        // Create a new note in the database
        ContentValues values = new ContentValues();
        long createdTime = System.currentTimeMillis();
        values.put(NoteColumns.CREATED_DATE, createdTime);
        values.put(NoteColumns.MODIFIED_DATE, createdTime);
        values.put(NoteColumns.TYPE, Notes.TYPE_NOTE);
        // 标注：新建记录标记为“本地已修改”，等待同步上传。
        values.put(NoteColumns.LOCAL_MODIFIED, 1);
        values.put(NoteColumns.PARENT_ID, folderId);
        Uri uri = context.getContentResolver().insert(Notes.CONTENT_NOTE_URI, values);

        long noteId = 0;
        try {
            noteId = Long.valueOf(uri.getPathSegments().get(1));
        } catch (NumberFormatException e) {
            Log.e(TAG, "Get note id error :" + e.toString());
            noteId = 0;
        }
        if (noteId == -1) {
            throw new IllegalStateException("Wrong note id:" + noteId);
        }
        return noteId;
    }

    // 标注：初始化差异容器和 NoteData。
    public Note() {
        mNoteDiffValues = new ContentValues();
        mNoteData = new NoteData();
    }

    // 标注：改 note 表字段：写入差异，同时置 LOCAL_MODIFIED 与修改时间。
    public void setNoteValue(String key, String value) {
        mNoteDiffValues.put(key, value);
        mNoteDiffValues.put(NoteColumns.LOCAL_MODIFIED, 1);
        mNoteDiffValues.put(NoteColumns.MODIFIED_DATE, System.currentTimeMillis());
    }

    // 标注：代理到 NoteData，记录正文差异。
    public void setTextData(String key, String value) {
        mNoteData.setTextData(key, value);
    }

    // 标注：记录正文 data 行 id（已有行才需要）。
    public void setTextDataId(long id) {
        mNoteData.setTextDataId(id);
    }

    // 标注：取正文 data 行 id。
    public long getTextDataId() {
        return mNoteData.mTextDataId;
    }

    // 标注：记录通话记录 data 行 id。
    public void setCallDataId(long id) {
        mNoteData.setCallDataId(id);
    }

    // 标注：代理到 NoteData，记录通话记录差异。
    public void setCallData(String key, String value) {
        mNoteData.setCallData(key, value);
    }

    // [新增] 代理方法：设置音频数据 ID
    // 标注：记录音频 data 行 id。
    public void setAudioDataId(long id) {
        mNoteData.setAudioDataId(id);
    }

    // [新增] 代理方法：设置音频具体数据（如路径、时长）
    // 标注：代理到 NoteData，记录音频差异。
    public void setAudioData(String key, String value) {
        mNoteData.setAudioData(key, value);
    }

    // 标注：note 表或任一 data 有差异，都算“本地已修改”。
    public boolean isLocalModified() {
        return mNoteDiffValues.size() > 0 || mNoteData.isLocalModified();
    }

    // 标注：提交入口：先更新 note 表差异，再批量提交 data 差异；
    // 即使 note 更新失败也继续写 data，优先保证内容不丢。
    public boolean syncNote(Context context, long noteId) {
        if (noteId <= 0) {
            throw new IllegalArgumentException("Wrong note id:" + noteId);
        }

        if (!isLocalModified()) {
            return true;
        }

        /**
         * In theory, once data changed, the note should be updated on {@link NoteColumns#LOCAL_MODIFIED} and
         * {@link NoteColumns#MODIFIED_DATE}. For data safety, though update note fails, we also update the
         * note data info
         */
        // 标注：先更新 note 行；失败只记录日志，不中断后面的 data 提交。
        if (context.getContentResolver().update(
                ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, noteId), mNoteDiffValues, null,
                null) == 0) {
            Log.e(TAG, "Update note error, should not happen");
            // Do not return, fall through
        }
        mNoteDiffValues.clear();

        // 标注：再提交 data 差异，失败则整体返回 false。
        if (mNoteData.isLocalModified()
                && (mNoteData.pushIntoContentResolver(context, noteId) == null)) {
            return false;
        }

        return true;
    }

    private class NoteData {
        private long mTextDataId;

        private ContentValues mTextDataValues;

        private long mCallDataId;

        private ContentValues mCallDataValues;

        private static final String TAG = "NoteData";

        // [新增] 音频数据 ID 和 ContentValues
        private long mAudioDataId;
        private ContentValues mAudioDataValues;

        // 标注：初始化三组差异容器（正文/通话/音频）。
        public NoteData() {
            mTextDataValues = new ContentValues();
            mCallDataValues = new ContentValues();
            mTextDataId = 0;
            mCallDataId = 0;
            //
            mAudioDataValues = new ContentValues();
            mAudioDataId = 0;
        }

        // 标注：三组差异任一非空即已修改。
        boolean isLocalModified() {
            return mTextDataValues.size() > 0 || mCallDataValues.size() > 0||mAudioDataValues.size() > 0;
        }

        // 标注：校验并记录正文 data 行 id。
        void setTextDataId(long id) {
            if(id <= 0) {
                throw new IllegalArgumentException("Text data id should larger than 0");
            }
            mTextDataId = id;
        }

        // 标注：校验并记录通话记录 data 行 id。
        void setCallDataId(long id) {
            if (id <= 0) {
                throw new IllegalArgumentException("Call data id should larger than 0");
            }
            mCallDataId = id;
        }

        // [新增] 设置音频 ID
        // 标注：校验并记录音频 data 行 id。
        void setAudioDataId(long id) {
            if (id <= 0) {
                throw new IllegalArgumentException("Audio data id should larger than 0");
            }
            mAudioDataId = id;
        }

        // 标注：写通话差异并更新 note 的修改标志。
        void setCallData(String key, String value) {
            mCallDataValues.put(key, value);
            mNoteDiffValues.put(NoteColumns.LOCAL_MODIFIED, 1);
            mNoteDiffValues.put(NoteColumns.MODIFIED_DATE, System.currentTimeMillis());
        }

        // 标注：写正文差异并更新 note 的修改标志。
        void setTextData(String key, String value) {
            mTextDataValues.put(key, value);
            mNoteDiffValues.put(NoteColumns.LOCAL_MODIFIED, 1);
            mNoteDiffValues.put(NoteColumns.MODIFIED_DATE, System.currentTimeMillis());
        }

        // [新增] 设置音频数据 Values
        // 标注：写音频差异并更新 note 的修改标志。
        void setAudioData(String key, String value) {
            mAudioDataValues.put(key, value);
            mNoteDiffValues.put(NoteColumns.LOCAL_MODIFIED, 1);
            mNoteDiffValues.put(NoteColumns.MODIFIED_DATE, System.currentTimeMillis());
        }

        // 标注：把三组差异批量提交：没有 id 的新行 insert，已有 id 的行 update，
        // 最后用 applyBatch 一次事务提交，避免只写成功一半。
        Uri pushIntoContentResolver(Context context, long noteId) {
            /**
             * Check for safety
             */
            if (noteId <= 0) {
                throw new IllegalArgumentException("Wrong note id:" + noteId);
            }

            ArrayList<ContentProviderOperation> operationList = new ArrayList<ContentProviderOperation>();
            ContentProviderOperation.Builder builder = null;

            if(mTextDataValues.size() > 0) {
                mTextDataValues.put(DataColumns.NOTE_ID, noteId);
                // 标注：id 为 0 说明是新增行，走 insert 并回填 id。
                if (mTextDataId == 0) {
                    mTextDataValues.put(DataColumns.MIME_TYPE, TextNote.CONTENT_ITEM_TYPE);
                    Uri uri = context.getContentResolver().insert(Notes.CONTENT_DATA_URI,
                            mTextDataValues);
                    try {
                        setTextDataId(Long.valueOf(uri.getPathSegments().get(1)));
                    } catch (NumberFormatException e) {
                        Log.e(TAG, "Insert new text data fail with noteId" + noteId);
                        mTextDataValues.clear();
                        return null;
                    }
                } else {
                    // 标注：已有 id 走 update，攒进批量操作列表。
                    builder = ContentProviderOperation.newUpdate(ContentUris.withAppendedId(
                            Notes.CONTENT_DATA_URI, mTextDataId));
                    builder.withValues(mTextDataValues);
                    operationList.add(builder.build());
                }
                mTextDataValues.clear();
            }

            if(mCallDataValues.size() > 0) {
                mCallDataValues.put(DataColumns.NOTE_ID, noteId);
                if (mCallDataId == 0) {
                    mCallDataValues.put(DataColumns.MIME_TYPE, CallNote.CONTENT_ITEM_TYPE);
                    Uri uri = context.getContentResolver().insert(Notes.CONTENT_DATA_URI,
                            mCallDataValues);
                    try {
                        setCallDataId(Long.valueOf(uri.getPathSegments().get(1)));
                    } catch (NumberFormatException e) {
                        Log.e(TAG, "Insert new call data fail with noteId" + noteId);
                        mCallDataValues.clear();
                        return null;
                    }
                } else {
                    builder = ContentProviderOperation.newUpdate(ContentUris.withAppendedId(
                            Notes.CONTENT_DATA_URI, mCallDataId));
                    builder.withValues(mCallDataValues);
                    operationList.add(builder.build());
                }
                mCallDataValues.clear();
            }
            // [新增] 音频数据的批量插入/更新逻辑
            if(mAudioDataValues.size() > 0) {
                mAudioDataValues.put(DataColumns.NOTE_ID, noteId);
                if (mAudioDataId == 0) {
                    // 插入新音频数据
                    mAudioDataValues.put(DataColumns.MIME_TYPE, Notes.AudioNote.CONTENT_ITEM_TYPE);
                    Uri uri = context.getContentResolver().insert(Notes.CONTENT_DATA_URI, mAudioDataValues);
                    try {
                        setAudioDataId(Long.valueOf(uri.getPathSegments().get(1)));
                    } catch (NumberFormatException e) {
                        Log.e(TAG, "Insert new audio data fail with noteId" + noteId);
                        mAudioDataValues.clear();
                        return null;
                    }
                } else {
                    // 更新现有音频数据
                    builder = ContentProviderOperation.newUpdate(ContentUris.withAppendedId(
                            Notes.CONTENT_DATA_URI, mAudioDataId));
                    builder.withValues(mAudioDataValues);
                    operationList.add(builder.build());
                }
                mAudioDataValues.clear();
            }

            if (operationList.size() > 0) {
                try {
                    ContentProviderResult[] results = context.getContentResolver().applyBatch(
                            Notes.AUTHORITY, operationList);
                    return (results == null || results.length == 0 || results[0] == null) ? null
                            : ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, noteId);
                } catch (RemoteException e) {
                    Log.e(TAG, String.format("%s: %s", e.toString(), e.getMessage()));
                    return null;
                } catch (OperationApplicationException e) {
                    Log.e(TAG, String.format("%s: %s", e.toString(), e.getMessage()));
                    return null;
                }
            }
            return null;
        }
    }
}
