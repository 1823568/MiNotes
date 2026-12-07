/*
 * [代码标注] 本文件由小组逐方法添加中文注释，用于说明同步实体的职责与同步协议。
 * 原文件路径：MetaData.java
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
import android.util.Log;

import net.micode.notes.tool.GTaskStringUtils;

import org.json.JSONException;
import org.json.JSONObject;


/**
 * 远端“元数据”节点，用来在 Google Tasks 中保存便签与任务列表的对应关系。
 *
 * <p>标注说明：Google Tasks 只有“列表/任务”两级结构，而小米便签还有“系统文件夹、
 * 回收站、通话记录”等概念。MetaData 通过一个隐藏任务记录这些映射关系，
 * 使本地模型可以无损地映射到远端模型。</p>
 */
public class MetaData extends Task {
    private final static String TAG = MetaData.class.getSimpleName();

    private String mRelatedGid = null;

    // 标注：写入被关联对象的 gid 与元信息 JSON。
    public void setMeta(String gid, JSONObject metaInfo) {
        try {
            metaInfo.put(GTaskStringUtils.META_HEAD_GTASK_ID, gid);
        } catch (JSONException e) {
            Log.e(TAG, "failed to put related gid");
        }
        setNotes(metaInfo.toString());
        setName(GTaskStringUtils.META_NOTE_NAME);
    }

    // 标注：读取被关联对象的 gid。
    public String getRelatedGid() {
        return mRelatedGid;
    }

    @Override
    // 标注：元数据本身不作为内容保存，仅在存在关联 gid 时上报。
    public boolean isWorthSaving() {
        return getNotes() != null;
    }

    @Override
    // 标注：从远端 JSON 解析元数据内容。
    public void setContentByRemoteJSON(JSONObject js) {
        super.setContentByRemoteJSON(js);
        if (getNotes() != null) {
            try {
                JSONObject metaInfo = new JSONObject(getNotes().trim());
                mRelatedGid = metaInfo.getString(GTaskStringUtils.META_HEAD_GTASK_ID);
            } catch (JSONException e) {
                Log.w(TAG, "failed to get related gid");
                mRelatedGid = null;
            }
        }
    }

    @Override
    // 标注：从本地 JSON 解析元数据内容。
    public void setContentByLocalJSON(JSONObject js) {
        // this function should not be called
        throw new IllegalAccessError("MetaData:setContentByLocalJSON should not be called");
    }

    @Override
    // 标注：把元数据序列化为本地 JSON。
    public JSONObject getLocalJSONFromContent() {
        throw new IllegalAccessError("MetaData:getLocalJSONFromContent should not be called");
    }

    @Override
    // 标注：元数据节点只做新增与删除，这里固定返回对应动作。
    public int getSyncAction(Cursor c) {
        throw new IllegalAccessError("MetaData:getSyncAction should not be called");
    }

}
