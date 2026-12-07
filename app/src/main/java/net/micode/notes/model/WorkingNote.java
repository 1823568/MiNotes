/*
 * [代码标注] 本文件由小组逐方法添加中文注释，用于说明编辑界面的内存模型与保存流程。
 * 原文件路径：WorkingNote.java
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

import android.appwidget.AppWidgetManager;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.text.TextUtils;
import android.util.Log;

import net.micode.notes.data.Notes;
import net.micode.notes.data.Notes.CallNote;
import net.micode.notes.data.Notes.DataColumns;
import net.micode.notes.data.Notes.DataConstants;
import net.micode.notes.data.Notes.NoteColumns;
import net.micode.notes.data.Notes.TextNote;
import net.micode.notes.tool.ResourceParser.NoteBgResources;


/**
 * 编辑界面使用的“工作副本”：把一条便签读成内存对象，改动先攒在 Note 里，
 * saveNote() 时统一落库。
 *
 * <p>标注说明：WorkingNote 是界面与数据层之间的缓冲——Activity 只操作它，
 * 不直接碰 Cursor；提醒时间、背景色、widget、清单模式等设置变化还会通过
 * NoteSettingChangedListener 回调界面刷新。语音便签的音频路径单独缓存在
 * mAudioPaths 里，便于播放和删除。</p>
 */
public class WorkingNote {
    // Note for the working note
    private Note mNote;
    // Note Id
    private long mNoteId;
    // Note content
    private String mContent;
    // Note mode
    private int mMode;

    private long mAlertDate;

    private long mModifiedDate;

    private int mBgColorId;

    private int mWidgetId;

    private int mWidgetType;

    private long mFolderId;

    private Context mContext;

    private static final String TAG = "WorkingNote";

    private boolean mIsDeleted;

    private NoteSettingChangedListener mNoteSettingStatusListener;

    public static final String[] DATA_PROJECTION = new String[] {
            DataColumns.ID,
            DataColumns.CONTENT,
            DataColumns.MIME_TYPE,
            DataColumns.DATA1,
            DataColumns.DATA2,
            DataColumns.DATA3,
            DataColumns.DATA4,
    };

    public static final String[] NOTE_PROJECTION = new String[] {
            NoteColumns.PARENT_ID,
            NoteColumns.ALERTED_DATE,
            NoteColumns.BG_COLOR_ID,
            NoteColumns.WIDGET_ID,
            NoteColumns.WIDGET_TYPE,
            NoteColumns.MODIFIED_DATE
    };

    private static final int DATA_ID_COLUMN = 0;

    private static final int DATA_CONTENT_COLUMN = 1;

    private static final int DATA_MIME_TYPE_COLUMN = 2;

    private static final int DATA_MODE_COLUMN = 3;

    private static final int NOTE_PARENT_ID_COLUMN = 0;

    private static final int NOTE_ALERTED_DATE_COLUMN = 1;

    private static final int NOTE_BG_COLOR_ID_COLUMN = 2;

    private static final int NOTE_WIDGET_ID_COLUMN = 3;

    private static final int NOTE_WIDGET_TYPE_COLUMN = 4;

    private static final int NOTE_MODIFIED_DATE_COLUMN = 5;

    // New note construct
    // 标注：新建便签：只建内存对象和空 Note，尚未写库。
    private WorkingNote(Context context, long folderId) {
        mContext = context;
        mAlertDate = 0;
        mModifiedDate = System.currentTimeMillis();
        mFolderId = folderId;
        mNote = new Note();
        mNoteId = 0;
        mIsDeleted = false;
        mMode = 0;
        mWidgetType = Notes.TYPE_WIDGET_INVALIDE;
    }

    // Existing note construct
    // 标注：打开已有便签：先 loadNote 从库里读出字段和内容。
    private WorkingNote(Context context, long noteId, long folderId) {
        mContext = context;
        mNoteId = noteId;
        mFolderId = folderId;
        mIsDeleted = false;
        mNote = new Note();
        loadNote();
    }

    // 标注：读 note 表：父文件夹、背景色、widget、提醒时间、修改时间。
    private void loadNote() {


        Cursor cursor = mContext.getContentResolver().query(
                ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, mNoteId), NOTE_PROJECTION, null,
                null, null);

        if (cursor != null) {
            if (cursor.moveToFirst()) {
                mFolderId = cursor.getLong(NOTE_PARENT_ID_COLUMN);
                mBgColorId = cursor.getInt(NOTE_BG_COLOR_ID_COLUMN);
                mWidgetId = cursor.getInt(NOTE_WIDGET_ID_COLUMN);
                mWidgetType = cursor.getInt(NOTE_WIDGET_TYPE_COLUMN);
                mAlertDate = cursor.getLong(NOTE_ALERTED_DATE_COLUMN);
                mModifiedDate = cursor.getLong(NOTE_MODIFIED_DATE_COLUMN);
            }
            cursor.close();
        } else {
            Log.e(TAG, "No note with id:" + mNoteId);
            throw new IllegalArgumentException("Unable to find note with id " + mNoteId);
        }
        loadNoteData();
    }

    private java.util.ArrayList<String> mAudioPaths = new java.util.ArrayList<String>();
    // 标注：读 data 行：正文、通话记录、音频路径分别处理。
    private void loadNoteData() {
        // [新增] 清空列表，防止重复
        if (mAudioPaths == null) {
            mAudioPaths = new java.util.ArrayList<String>();
        } else {
            mAudioPaths.clear();
        }
        Cursor cursor = mContext.getContentResolver().query(Notes.CONTENT_DATA_URI, DATA_PROJECTION,
                DataColumns.NOTE_ID + "=?", new String[] {
                    String.valueOf(mNoteId)
                }, null);

        if (cursor != null) {
            if (cursor.moveToFirst()) {
                do {
                    String type = cursor.getString(DATA_MIME_TYPE_COLUMN);
                    // 标注：按 mime 类型分别装载：正文、通话记录、音频。
                    if (DataConstants.NOTE.equals(type)) {
                        mContent = cursor.getString(DATA_CONTENT_COLUMN);
                        mMode = cursor.getInt(DATA_MODE_COLUMN);
                        mNote.setTextDataId(cursor.getLong(DATA_ID_COLUMN));
                    } else if (DataConstants.CALL_NOTE.equals(type)) {
                        mNote.setCallDataId(cursor.getLong(DATA_ID_COLUMN));
                    // 标注：音频行只收集路径，播放时再按需打开。
                    } else if (Notes.AudioNote.CONTENT_ITEM_TYPE.equals(type)) {
                        // [关键] 读取音频数据
                        // 确保您在 Notes.java 里定义了 AudioNote.CONTENT_ITEM_TYPE
                        // 如果没有定义 AudioNote 类，也可以直接用字符串 "vnd.android.cursor.item/audio_note"
                        String path = cursor.getString(DATA_CONTENT_COLUMN);
                        mAudioPaths.add(path);
                    } else {
                        Log.d(TAG, "Wrong note type with type:" + type);
                    }
                } while (cursor.moveToNext());
            }
            cursor.close();
        } else {
            Log.e(TAG, "No data with id:" + mNoteId);
            throw new IllegalArgumentException("Unable to find note's data with id " + mNoteId);
        }
    }

    // 3. 提供 Getter 方法给 Activity 使用
    // 标注：把音频路径列表交给界面，用于逐条播放。
    public java.util.List<String> getAudioPaths() {
        return mAudioPaths;
    }
    // 标注：工厂方法：新建空便签并应用默认背景色和 widget 信息。
    public static WorkingNote createEmptyNote(Context context, long folderId, int widgetId,
            int widgetType, int defaultBgColorId) {
        WorkingNote note = new WorkingNote(context, folderId);
        note.setBgColorId(defaultBgColorId);
        note.setWidgetId(widgetId);
        note.setWidgetType(widgetType);
        return note;
    }

    // 标注：工厂方法：按 id 打开已有便签。
    public static WorkingNote load(Context context, long id) {
        return new WorkingNote(context, id, 0);
    }

    // 标注：保存总入口：新便签先申请 id，再把差异同步到库；有 widget 时通知刷新。
    public synchronized boolean saveNote() {
        if (isWorthSaving()) {
            if (!existInDatabase()) {
                // 标注：新便签先申请一个 id，后续保存才能走 update。
                if ((mNoteId = Note.getNewNoteId(mContext, mFolderId)) == 0) {
                    Log.e(TAG, "Create new note fail with id:" + mNoteId);
                    return false;
                }
            }

            mNote.syncNote(mContext, mNoteId);

            /**
             * Update widget content if there exist any widget of this note
             */
            if (mWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
                    && mWidgetType != Notes.TYPE_WIDGET_INVALIDE
                    && mNoteSettingStatusListener != null) {
                mNoteSettingStatusListener.onWidgetChanged();
            }
            return true;
        } else {
            return false;
        }
    }

    // 标注：id>0 表示已经入库。
    public boolean existInDatabase() {
        return mNoteId > 0;
    }

    // 标注：三种情况不保存——已删除、新便签且内容为空、已有便签但没有本地修改。
    private boolean isWorthSaving() {
        // 标注：三种“不值得保存”的情况在这里集中判断。
        if (mIsDeleted || (!existInDatabase() && TextUtils.isEmpty(mContent))
                || (existInDatabase() && !mNote.isLocalModified())) {
            return false;
        } else {
            return true;
        }
    }

    // 标注：注册界面回调，设置变化时由本类主动通知。
    public void setOnSettingStatusChangedListener(NoteSettingChangedListener l) {
        mNoteSettingStatusListener = l;
    }

    // 标注：改提醒时间并回调界面（用于刷新闹钟图标）。
    public void setAlertDate(long date, boolean set) {
        if (date != mAlertDate) {
            mAlertDate = date;
            mNote.setNoteValue(NoteColumns.ALERTED_DATE, String.valueOf(mAlertDate));
        }
        if (mNoteSettingStatusListener != null) {
            mNoteSettingStatusListener.onClockAlertChanged(date, set);
        }
    }

    // 标注：标记删除，同时通知 widget 刷新。
    public void markDeleted(boolean mark) {
        mIsDeleted = mark;
        if (mWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
                && mWidgetType != Notes.TYPE_WIDGET_INVALIDE && mNoteSettingStatusListener != null) {
                mNoteSettingStatusListener.onWidgetChanged();
        }
    }

    // 标注：改背景色，回调界面并记录差异。
    public void setBgColorId(int id) {
        if (id != mBgColorId) {
            mBgColorId = id;
            if (mNoteSettingStatusListener != null) {
                mNoteSettingStatusListener.onBackgroundColorChanged();
            }
            mNote.setNoteValue(NoteColumns.BG_COLOR_ID, String.valueOf(id));
        }
    }

    // 标注：切换普通/清单模式，回调界面并记录差异。
    public void setCheckListMode(int mode) {
        if (mMode != mode) {
            if (mNoteSettingStatusListener != null) {
                mNoteSettingStatusListener.onCheckListModeChanged(mMode, mode);
            }
            mMode = mode;
            mNote.setTextData(TextNote.MODE, String.valueOf(mMode));
        }
    }

    // 标注：改 widget 类型。
    public void setWidgetType(int type) {
        if (type != mWidgetType) {
            mWidgetType = type;
            mNote.setNoteValue(NoteColumns.WIDGET_TYPE, String.valueOf(mWidgetType));
        }
    }

    // 标注：改 widget id。
    public void setWidgetId(int id) {
        if (id != mWidgetId) {
            mWidgetId = id;
            mNote.setNoteValue(NoteColumns.WIDGET_ID, String.valueOf(mWidgetId));
        }
    }

    // 标注：改正文；内容真的变化才写入差异。
    public void setWorkingText(String text) {
        // 标注：内容没变就不产生差异，避免无意义的写库和同步。
        if (!TextUtils.equals(mContent, text)) {
            mContent = text;
            mNote.setTextData(DataColumns.CONTENT, mContent);
        }
    }

    // 标注：转成通话记录便签：写号码/时间，并把父文件夹改成通话记录文件夹。
    public void convertToCallNote(String phoneNumber, long callDate) {
        mNote.setCallData(CallNote.CALL_DATE, String.valueOf(callDate));
        mNote.setCallData(CallNote.PHONE_NUMBER, phoneNumber);
        mNote.setNoteValue(NoteColumns.PARENT_ID, String.valueOf(Notes.ID_CALL_RECORD_FOLDER));
    }

    // [新增] 提供给 Activity 的保存接口
    // 标注：转成语音便签：写音频路径与时长，同时加入内存列表。
    public void convertToAudioNote(String audioPath, long duration) {
        mNote.setAudioData(Notes.DataColumns.CONTENT, audioPath);
        mNote.setAudioData(Notes.AudioNote.DURATION, String.valueOf(duration));
        mNote.setNoteValue(Notes.NoteColumns.TYPE, String.valueOf(Notes.TYPE_NOTE)); // 保持为普通便签类型，或定义新类型

        // 同步更新内存中的列表！
        if (mAudioPaths == null) {
            mAudioPaths = new java.util.ArrayList<String>();
        }
        mAudioPaths.add(audioPath);
    }

    /**
     * [新增] 删除指定的语音数据
     * @param path 语音文件的绝对路径
     * @return 是否删除成功
     */
    // 标注：删除一条音频：先移出内存列表，再按 note_id + mime + path 删库。
    public boolean discardAudioData(String path) {
        // 1. 从内存缓存列表中移除 (防止 UI 刷新时复现)
        if (mAudioPaths != null) {
            mAudioPaths.remove(path);
        }

        // 2. 从数据库中彻底移除
        // 逻辑：删除表 'data' 中同时满足 note_id, mime_type 和 content(路径) 的记录
        if (mNoteId > 0) {
            String selection = Notes.DataColumns.NOTE_ID + "=? AND " +
                    Notes.DataColumns.MIME_TYPE + "=? AND " +
                    Notes.DataColumns.CONTENT + "=?";

            String[] selectionArgs = new String[] {
                    String.valueOf(mNoteId),
                    Notes.AudioNote.CONTENT_ITEM_TYPE, // 之前定义的音频类型常量
                    path
            };

            try {
                int count = mContext.getContentResolver().delete(
                        Notes.CONTENT_DATA_URI,
                        selection,
                        selectionArgs
                );
                return count > 0;
            } catch (Exception e) {
                Log.e(TAG, "Failed to delete audio data from db", e);
                return false;
            }
        }
        return false;
    }
    // 标注：提醒时间大于 0 表示设过闹钟。
    public boolean hasClockAlert() {
        return (mAlertDate > 0 ? true : false);
    }

    public String getContent() {
        return mContent;
    }

    public long getAlertDate() {
        return mAlertDate;
    }

    public long getModifiedDate() {
        return mModifiedDate;
    }

    public int getBgColorResId() {
        return NoteBgResources.getNoteBgResource(mBgColorId);
    }

    public int getBgColorId() {
        return mBgColorId;
    }

    public int getTitleBgResId() {
        return NoteBgResources.getNoteTitleBgResource(mBgColorId);
    }

    public int getCheckListMode() {
        return mMode;
    }

    public long getNoteId() {
        return mNoteId;
    }

    public long getFolderId() {
        return mFolderId;
    }

    public int getWidgetId() {
        return mWidgetId;
    }

    public int getWidgetType() {
        return mWidgetType;
    }

    // 标注：界面回调接口——设置变化时由 WorkingNote 通知 Activity 刷新。
    public interface NoteSettingChangedListener {
        /**
         * Called when the background color of current note has just changed
         */
        void onBackgroundColorChanged();

        /**
         * Called when user set clock
         */
        void onClockAlertChanged(long date, boolean set);

        /**
         * Call when user create note from widget
         */
        void onWidgetChanged();

        /**
         * Call when switch between check list mode and normal mode
         * @param oldMode is previous mode before change
         * @param newMode is new mode
         */
        void onCheckListModeChanged(int oldMode, int newMode);
    }
}
