package com.fengfeng.notebook.network

import com.fengfeng.notebook.network.dto.DeleteRecordData
import com.fengfeng.notebook.network.dto.FeishuResponse
import com.fengfeng.notebook.network.dto.FieldCreateRequest
import com.fengfeng.notebook.network.dto.FieldListData
import com.fengfeng.notebook.network.dto.FieldUpdateRequest
import com.fengfeng.notebook.network.dto.FieldWrapper
import com.fengfeng.notebook.network.dto.MediaFinishRequest
import com.fengfeng.notebook.network.dto.MediaPrepareData
import com.fengfeng.notebook.network.dto.MediaPrepareRequest
import com.fengfeng.notebook.network.dto.MediaTmpUrlsData
import com.fengfeng.notebook.network.dto.MediaUploadData
import com.fengfeng.notebook.network.dto.OAuthTokenRequest
import com.fengfeng.notebook.network.dto.OAuthTokenResponse
import com.fengfeng.notebook.network.dto.RecordBatchCreateData
import com.fengfeng.notebook.network.dto.RecordBatchCreateRequest
import com.fengfeng.notebook.network.dto.RecordBatchDeleteData
import com.fengfeng.notebook.network.dto.RecordBatchDeleteRequest
import com.fengfeng.notebook.network.dto.RecordBatchUpdateData
import com.fengfeng.notebook.network.dto.RecordBatchUpdateRequest
import com.fengfeng.notebook.network.dto.RecordFieldsRequest
import com.fengfeng.notebook.network.dto.RecordListData
import com.fengfeng.notebook.network.dto.RecordWrapper
import com.fengfeng.notebook.network.dto.SearchRecordRequest
import com.fengfeng.notebook.network.dto.SendMessageData
import com.fengfeng.notebook.network.dto.SendMessageRequest
import com.fengfeng.notebook.network.dto.TenantTokenRequest
import com.fengfeng.notebook.network.dto.TenantTokenResponse
import com.fengfeng.notebook.network.dto.UserInfoResponse
import com.fengfeng.notebook.network.dto.WikiNodeResponse
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * 飞书开放平台接口。基础地址：https://open.feishu.cn
 *
 * 只保留本应用用得到的：应用 token、用户 OAuth、多维表格读写、发消息。
 */
interface FeishuApi {

    // ─────────── 鉴权 ───────────

    @POST("/open-apis/auth/v3/tenant_access_token/internal")
    suspend fun tenantAccessToken(@Body body: TenantTokenRequest): TenantTokenResponse

    @POST("/open-apis/authen/v2/oauth/token")
    suspend fun oauthToken(@Body body: OAuthTokenRequest): OAuthTokenResponse

    @GET("/open-apis/authen/v1/user_info")
    suspend fun userInfo(@Header("Authorization") bearer: String): UserInfoResponse

    // ─────────── 多维表格：字段 ───────────

    @GET("/open-apis/bitable/v1/apps/{app_token}/tables/{table_id}/fields")
    suspend fun listFields(
        @Header("Authorization") bearer: String,
        @Path("app_token") appToken: String,
        @Path("table_id") tableId: String,
        @Query("page_size") pageSize: Int,
        @Query("page_token") pageToken: String?,
    ): FeishuResponse<FieldListData>

    /** 新建字段（选项表缺列时补建） */
    @POST("/open-apis/bitable/v1/apps/{app_token}/tables/{table_id}/fields")
    suspend fun createField(
        @Header("Authorization") bearer: String,
        @Path("app_token") appToken: String,
        @Path("table_id") tableId: String,
        @Body body: FieldCreateRequest,
    ): FeishuResponse<FieldWrapper>

    /** 更新字段（只用来把新选项补进单选字段的 options） */
    @PUT("/open-apis/bitable/v1/apps/{app_token}/tables/{table_id}/fields/{field_id}")
    suspend fun updateField(
        @Header("Authorization") bearer: String,
        @Path("app_token") appToken: String,
        @Path("table_id") tableId: String,
        @Path("field_id") fieldId: String,
        @Body body: FieldUpdateRequest,
    ): FeishuResponse<FieldWrapper>

    /** 删除字段（清理不该存在的列） */
    @DELETE("/open-apis/bitable/v1/apps/{app_token}/tables/{table_id}/fields/{field_id}")
    suspend fun deleteField(
        @Header("Authorization") bearer: String,
        @Path("app_token") appToken: String,
        @Path("table_id") tableId: String,
        @Path("field_id") fieldId: String,
    ): FeishuResponse<Unit>

    // ─────────── 多维表格：记录 ───────────

    @POST("/open-apis/bitable/v1/apps/{app_token}/tables/{table_id}/records")
    suspend fun createRecord(
        @Header("Authorization") bearer: String,
        @Path("app_token") appToken: String,
        @Path("table_id") tableId: String,
        @Body body: RecordFieldsRequest,
    ): FeishuResponse<RecordWrapper>

    @POST("/open-apis/bitable/v1/apps/{app_token}/tables/{table_id}/records/batch_create")
    suspend fun batchCreateRecords(
        @Header("Authorization") bearer: String,
        @Path("app_token") appToken: String,
        @Path("table_id") tableId: String,
        @Body body: RecordBatchCreateRequest,
    ): FeishuResponse<RecordBatchCreateData>

    @POST("/open-apis/bitable/v1/apps/{app_token}/tables/{table_id}/records/batch_update")
    suspend fun batchUpdateRecords(
        @Header("Authorization") bearer: String,
        @Path("app_token") appToken: String,
        @Path("table_id") tableId: String,
        @Body body: RecordBatchUpdateRequest,
    ): FeishuResponse<RecordBatchUpdateData>

    @POST("/open-apis/bitable/v1/apps/{app_token}/tables/{table_id}/records/batch_delete")
    suspend fun batchDeleteRecords(
        @Header("Authorization") bearer: String,
        @Path("app_token") appToken: String,
        @Path("table_id") tableId: String,
        @Body body: RecordBatchDeleteRequest,
    ): FeishuResponse<RecordBatchDeleteData>

    @PUT("/open-apis/bitable/v1/apps/{app_token}/tables/{table_id}/records/{record_id}")
    suspend fun updateRecord(
        @Header("Authorization") bearer: String,
        @Path("app_token") appToken: String,
        @Path("table_id") tableId: String,
        @Path("record_id") recordId: String,
        @Body body: RecordFieldsRequest,
    ): FeishuResponse<RecordWrapper>

    @DELETE("/open-apis/bitable/v1/apps/{app_token}/tables/{table_id}/records/{record_id}")
    suspend fun deleteRecord(
        @Header("Authorization") bearer: String,
        @Path("app_token") appToken: String,
        @Path("table_id") tableId: String,
        @Path("record_id") recordId: String,
    ): FeishuResponse<DeleteRecordData>

    @POST("/open-apis/bitable/v1/apps/{app_token}/tables/{table_id}/records/search")
    suspend fun searchRecords(
        @Header("Authorization") bearer: String,
        @Path("app_token") appToken: String,
        @Path("table_id") tableId: String,
        @Query("page_size") pageSize: Int,
        @Query("page_token") pageToken: String?,
        @Body body: SearchRecordRequest,
    ): FeishuResponse<RecordListData>

    // ─────────── 素材（图片 / 视频） ───────────

    /** 上传素材（≤20MB） */
    @Multipart
    @POST("/open-apis/drive/v1/medias/upload_all")
    suspend fun uploadMediaAll(
        @Header("Authorization") bearer: String,
        @Part("file_name") fileName: RequestBody,
        @Part("parent_type") parentType: RequestBody,
        @Part("parent_node") parentNode: RequestBody,
        @Part("size") size: RequestBody,
        @Part file: MultipartBody.Part,
    ): FeishuResponse<MediaUploadData>

    /** 分片上传：预上传 */
    @POST("/open-apis/drive/v1/medias/upload_prepare")
    suspend fun mediaPrepare(
        @Header("Authorization") bearer: String,
        @Body body: MediaPrepareRequest,
    ): FeishuResponse<MediaPrepareData>

    /** 分片上传：传一片 */
    @Multipart
    @POST("/open-apis/drive/v1/medias/upload_part")
    suspend fun mediaUploadPart(
        @Header("Authorization") bearer: String,
        @Part("upload_id") uploadId: RequestBody,
        @Part("seq") seq: RequestBody,
        @Part("size") size: RequestBody,
        @Part file: MultipartBody.Part,
    ): FeishuResponse<MediaUploadData>

    /** 批量取临时下载链接（图片/视频点开查看用） */
    @GET("/open-apis/drive/v1/medias/batch_get_tmp_download_url")
    suspend fun tmpDownloadUrls(
        @Header("Authorization") bearer: String,
        @Query("file_tokens") fileTokens: List<String>,
    ): FeishuResponse<MediaTmpUrlsData>

    /** 分片上传：收尾，返回 file_token */
    @POST("/open-apis/drive/v1/medias/upload_finish")
    suspend fun mediaFinish(
        @Header("Authorization") bearer: String,
        @Body body: MediaFinishRequest,
    ): FeishuResponse<MediaUploadData>

    // ─────────── 知识库 ───────────

    @GET("/open-apis/wiki/v2/spaces/get_node")
    suspend fun getWikiNode(
        @Header("Authorization") bearer: String,
        @Query("token") token: String,
    ): WikiNodeResponse

    // ─────────── 消息 ───────────

    @POST("/open-apis/im/v1/messages")
    suspend fun sendMessage(
        @Header("Authorization") bearer: String,
        @Query("receive_id_type") receiveIdType: String,
        @Body body: SendMessageRequest,
    ): FeishuResponse<SendMessageData>
}
