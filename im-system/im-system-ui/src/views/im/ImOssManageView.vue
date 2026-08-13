<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView from './components/ImAdminDataView.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi } from '@/api'
import { OSS_FINISH_FLAG, THUMBNAIL_FLAG } from './im-field-maps'

const config: ImAdminPageConfig = {
  title: 'OSS 管理',
  description: '管理文件、图片、未完成上传和 bucket 统计。',
  tabs: [
    {
      key: 'files',
      label: '文件',
      filters: [{ key: 'keyword', label: '文件名 / 对象键' }, { key: 'bucketName', label: 'Bucket' }],
      columns: [
        { prop: 'bucketName', label: 'Bucket' },
        { prop: 'fileName', label: '文件名' ,width: 180 },
        { prop: 'contentType', label: '类型' },
        { prop: 'fileSize', label: '大小', type: 'bytes', width: 110 },
        { prop: 'finish', label: '状态', type: 'enum', map: OSS_FINISH_FLAG },
        { prop: 'createTime', label: '创建时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.oss.files,
      detailLoader: (row) => imAdminApi.oss.fileDetail(String(row.id)),
      media: { download: true },
      removeHandler: (row) => imAdminApi.oss.removeFile(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.oss.batchRemoveFiles(rows.map((row) => String(row.id))),
      rowActions: [
        { key: 'finish', label: '标记完成', confirm: '确认标记该文件为已完成？', handler: (row) => imAdminApi.oss.finishFile(String(row.id)) }
      ]
    },
    {
      key: 'uploads',
      label: '未完成上传',
      filters: [{ key: 'keyword', label: '文件名 / 对象键' }, { key: 'bucketName', label: 'Bucket' }],
      columns: [
        { prop: 'bucketName', label: 'Bucket' },
        { prop: 'fileName', label: '文件名' },
        { prop: 'objectKey', label: '对象键', width: 240 },
        { prop: 'uploadId', label: '上传ID' },
        { prop: 'createTime', label: '创建时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.oss.uploads,
      batchRemoveHandler: (rows) => imAdminApi.oss.batchRemoveFiles(rows.map((row) => String(row.id)))
    },
    {
      key: 'images',
      label: '图片',
      filters: [{ key: 'keyword', label: '文件名 / 对象键' }, { key: 'bucketName', label: 'Bucket' }],
      columns: [
        { prop: 'bucketName', label: 'Bucket' },
        { prop: 'objectKey', label: '对象键', width: 240 },
        { prop: 'contentType', label: '类型' },
        { prop: 'fileSize', label: '大小', type: 'bytes', width: 110 },
        { prop: 'hasThumbnail', label: '缩略图', type: 'enum', map: THUMBNAIL_FLAG },
        { prop: 'createTime', label: '创建时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.oss.images,
      detailLoader: (row) => imAdminApi.oss.imageDetail(String(row.id)),
      media: { image: true, cardView: true, download: true },
      removeHandler: (row) => imAdminApi.oss.removeImage(String(row.id)),
      batchRemoveHandler: (rows) => imAdminApi.oss.batchRemoveImages(rows.map((row) => String(row.id)))
    },
    {
      key: 'buckets',
      label: 'Bucket 统计',
      filters: [],
      columns: [
        { prop: 'bucketName', label: 'Bucket' },
        { prop: 'totalFiles', label: '文件数' },
        { prop: 'finishedFiles', label: '已完成' },
        { prop: 'unfinishedFiles', label: '未完成' },
        { prop: 'imageFiles', label: '图片数' },
        { prop: 'totalBytes', label: '总大小', type: 'bytes', width: 120 }
      ],
      loader: async () => imAdminApi.oss.bucketStats()
    }
  ]
}
</script>
