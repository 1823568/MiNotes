/*
 * [代码标注] 本文件由小组逐方法添加中文注释，用于说明同步实体的职责与同步协议。
 * 原文件路径：Node.java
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

package net.micode.notes.gtask.data;

import android.database.Cursor;

import org.json.JSONObject;

/**
 * 同步节点抽象类。
 *
 * <p>标注说明：Node 把“远端对象”的公共属性（全局 id、名称、最后修改时间、删除标记）
 * 和“同步动作协议”（生成创建/更新报文、按本地游标判定同步动作）收敛到一处，
 * 具体的报文格式由子类 Task / TaskList 实现，属于典型的模板方法模式。</p>
 */
public abstract class Node {
    public static final int SYNC_ACTION_NONE = 0;

    public static final int SYNC_ACTION_ADD_REMOTE = 1;

    public static final int SYNC_ACTION_ADD_LOCAL = 2;

    public static final int SYNC_ACTION_DEL_REMOTE = 3;

    public static final int SYNC_ACTION_DEL_LOCAL = 4;

    public static final int SYNC_ACTION_UPDATE_REMOTE = 5;

    public static final int SYNC_ACTION_UPDATE_LOCAL = 6;

    public static final int SYNC_ACTION_UPDATE_CONFLICT = 7;

    public static final int SYNC_ACTION_ERROR = 8;

    private String mGid;

    private String mName;

    private long mLastModified;

    private boolean mDeleted;

    public Node() {
        mGid = null;
        mName = "";
        mLastModified = 0;
        mDeleted = false;
    }

    public abstract JSONObject getCreateAction(int actionId);

    public abstract JSONObject getUpdateAction(int actionId);

    public abstract void setContentByRemoteJSON(JSONObject js);

    public abstract void setContentByLocalJSON(JSONObject js);

    public abstract JSONObject getLocalJSONFromContent();

    public abstract int getSyncAction(Cursor c);

    // 标注：设置远端全局 id，用于把本地记录与 Google Tasks 中的对象关联起来。
    public void setGid(String gid) {
        this.mGid = gid;
    }

    // 标注：设置节点名称（便签摘要或文件夹名）。
    public void setName(String name) {
        this.mName = name;
    }

    // 标注：记录最后修改时间，用于冲突判定。
    public void setLastModified(long lastModified) {
        this.mLastModified = lastModified;
    }

    // 标注：标记该节点是否已在远端删除。
    public void setDeleted(boolean deleted) {
        this.mDeleted = deleted;
    }

    // 标注：读取远端全局 id。
    public String getGid() {
        return this.mGid;
    }

    // 标注：读取节点名称。
    public String getName() {
        return this.mName;
    }

    // 标注：读取最后修改时间。
    public long getLastModified() {
        return this.mLastModified;
    }

    // 标注：读取删除标记。
    public boolean getDeleted() {
        return this.mDeleted;
    }

}
