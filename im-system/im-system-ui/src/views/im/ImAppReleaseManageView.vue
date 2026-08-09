<template>
  <div class="admin-page release-page">
    <AdminMasterDetail master-width="420px">
      <template #master>
        <div class="release-pane release-pane--apps">
          <div class="pane-head pane-head--stack">
            <div class="pane-title">
              <span>{{ t('im.release.apps') }}</span>
              <el-tag type="info" size="small" effect="plain" round>{{ appPage.total }}</el-tag>
            </div>
            <div class="pane-actions">
              <el-input v-model="appKeyword" size="small" :placeholder="t('im.release.searchApp')" clearable @keyup.enter="loadApps" />
              <el-button type="primary" size="small" :icon="Plus" @click="openAppDialog()">{{ t('common.add') }}</el-button>
              <el-button size="small" circle :icon="Refresh" @click="loadApps" />
            </div>
          </div>
          <AdminTablePanel :data="appPage.records" size="small" stripe highlight-current-row class="release-table" @current-change="selectApp">
            <el-table-column prop="appName" :label="t('im.release.appName')" min-width="150" show-overflow-tooltip />
            <el-table-column prop="appCode" :label="t('im.release.appCode')" min-width="140" show-overflow-tooltip />
            <el-table-column :label="t('common.actions')" width="88" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click.stop="openAppDialog(row)">{{ t('common.edit') }}</el-button>
              </template>
            </el-table-column>
          </AdminTablePanel>
        </div>
      </template>

      <template #detail>
        <div class="release-pane release-pane--main">
          <div class="pane-head">
            <div class="pane-title-block">
              <h2>{{ selectedApp?.appName || t('im.release.versions') }}</h2>
              <p v-if="selectedApp">{{ selectedApp.appCode }} · {{ selectedApp.bundleId || '-' }}</p>
            </div>
            <div class="pane-actions pane-actions--right">
              <el-select v-model="releaseQuery.channel" size="small" class="small-select" @change="loadReleases">
                <el-option label="stable" value="stable" />
                <el-option label="beta" value="beta" />
                <el-option label="alpha" value="alpha" />
                <el-option label="canary" value="canary" />
                <el-option label="nightly" value="nightly" />
                <el-option label="internal" value="internal" />
                <el-option label="store" value="store" />
              </el-select>
              <el-button :disabled="!selectedApp" size="small" type="primary" :icon="Plus" @click="openReleaseDialog()">
                {{ t('im.release.addVersion') }}
              </el-button>
              <el-button :disabled="!selectedApp" size="small" :icon="Document" @click="previewLatest">{{ t('im.release.latest') }}</el-button>
            </div>
          </div>

          <el-tabs v-model="activeTab" class="release-tabs">
        <el-tab-pane :label="t('im.release.versions')" name="versions">
          <AdminTablePanel :data="releasePage.records" size="small" stripe highlight-current-row class="release-table" @current-change="selectRelease">
            <el-table-column prop="version" :label="t('im.release.version')" width="120" />
            <el-table-column prop="tagName" label="Tag" width="120" />
            <el-table-column prop="channel" :label="t('im.release.channel')" width="100" />
            <el-table-column :label="t('im.release.flags')" width="150">
              <template #default="{ row }">
                <el-tag v-if="row.draft" type="info" effect="plain">{{ t('im.release.draftFlag') }}</el-tag>
                <el-tag v-if="row.prerelease" type="warning" effect="plain">{{ t('im.release.prerelease') }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column :label="t('im.release.status')" width="120">
              <template #default="{ row }">
                <el-select :model-value="row.releaseStatus" size="small" @change="(value) => changeReleaseStatus(row, value)">
                  <el-option :label="t('im.release.draft')" :value="0" />
                  <el-option :label="t('im.release.published')" :value="1" />
                  <el-option :label="t('im.release.paused')" :value="2" />
                  <el-option :label="t('im.release.offline')" :value="3" />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column :label="t('im.release.force')" width="90">
              <template #default="{ row }">
                <el-tag :type="row.forceUpdate ? 'danger' : 'info'" effect="plain">{{ row.forceUpdate ? t('common.yes') : t('common.no') }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="rolloutPercent" :label="t('im.release.rollout')" width="100" />
            <el-table-column prop="publishTime" :label="t('im.release.publishTime')" width="170" />
            <el-table-column prop="releaseNotes" :label="t('im.release.notes')" min-width="220" show-overflow-tooltip />
            <el-table-column :label="t('common.actions')" width="160" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click.stop="openReleaseDialog(row)">{{ t('common.edit') }}</el-button>
                <el-button link type="primary" @click.stop="selectRelease(row); activeTab = 'assets'">{{ t('im.release.assets') }}</el-button>
              </template>
            </el-table-column>
          </AdminTablePanel>
        </el-tab-pane>

        <el-tab-pane :label="t('im.release.assets')" name="assets">
          <div class="asset-toolbar">
            <div>{{ selectedRelease ? `${selectedRelease.version} / ${selectedRelease.channel}` : t('im.release.selectVersion') }}</div>
            <el-button :disabled="!selectedRelease" type="primary" :icon="Upload" @click="openUploadDialog">{{ t('im.release.uploadPackage') }}</el-button>
          </div>
          <AdminTablePanel :data="assetPage.records" size="small" stripe class="release-table">
            <el-table-column prop="target" label="Target" width="150" />
            <el-table-column prop="distributionType" :label="t('im.release.distributionType')" width="120" />
            <el-table-column prop="assetKind" :label="t('im.release.assetKind')" width="130" />
            <el-table-column prop="variant" :label="t('im.release.variant')" width="110" />
            <el-table-column prop="packageType" :label="t('im.release.packageType')" width="110" />
            <el-table-column prop="fileName" :label="t('im.release.fileName')" min-width="220" show-overflow-tooltip />
            <el-table-column prop="fileSize" :label="t('im.release.fileSize')" width="110">
              <template #default="{ row }">{{ formatBytes(Number(row.fileSize || 0)) }}</template>
            </el-table-column>
            <el-table-column prop="checksum" :label="t('im.release.checksum')" min-width="180" show-overflow-tooltip />
            <el-table-column :label="t('common.status')" width="90">
              <template #default="{ row }">
                <el-switch :model-value="row.status === 1" @change="(enabled) => changeAssetStatus(row, enabled)" />
              </template>
            </el-table-column>
            <el-table-column prop="downloadCount" :label="t('im.release.downloads')" width="100" />
            <el-table-column :label="t('common.actions')" width="140" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openAssetDialog(row)">{{ t('common.detail') }}</el-button>
                <el-button link type="danger" @click="removeAsset(row)">{{ t('common.delete') }}</el-button>
              </template>
            </el-table-column>
          </AdminTablePanel>
        </el-tab-pane>
          </el-tabs>
        </div>
      </template>
    </AdminMasterDetail>

    <AdminFormDialog v-model="appDialog.visible" :title="appDialog.form.id ? t('im.release.editApp') : t('im.release.addApp')" @confirm="submitApp">
      <el-form :model="appDialog.form" label-width="110px">
        <el-form-item :label="t('im.release.appName')" required><el-input v-model="appDialog.form.appName" /></el-form-item>
        <el-form-item :label="t('im.release.appCode')" required><el-input v-model="appDialog.form.appCode" /></el-form-item>
        <el-form-item :label="t('im.release.appType')" required>
          <el-select v-model="appDialog.form.appType">
            <el-option label="desktop" value="desktop" />
            <el-option label="mobile" value="mobile" />
            <el-option label="web" value="web" />
            <el-option label="server" value="server" />
            <el-option label="cli" value="cli" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('im.release.bundleId')"><el-input v-model="appDialog.form.bundleId" /></el-form-item>
        <el-form-item :label="t('im.release.owner')"><el-input v-model="appDialog.form.ownerName" /></el-form-item>
        <el-form-item :label="t('common.status')"><el-switch v-model="appDialog.form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item :label="t('common.remark')"><el-input v-model="appDialog.form.description" type="textarea" :rows="3" /></el-form-item>
      </el-form>
    </AdminFormDialog>

    <AdminFormDialog v-model="releaseDialog.visible" :title="releaseDialog.form.id ? t('im.release.editVersion') : t('im.release.addVersion')" @confirm="submitRelease">
      <el-form :model="releaseDialog.form" label-width="120px" class="release-form">
        <el-form-item :label="t('im.release.version')" required><el-input v-model="releaseDialog.form.version" placeholder="1.0.0" /></el-form-item>
        <el-form-item label="Tag"><el-input v-model="releaseDialog.form.tagName" placeholder="v1.0.0" /></el-form-item>
        <el-form-item :label="t('im.release.releaseName')"><el-input v-model="releaseDialog.form.releaseName" /></el-form-item>
        <el-form-item :label="t('im.release.targetCommitish')"><el-input v-model="releaseDialog.form.targetCommitish" placeholder="main / commit sha" /></el-form-item>
        <el-form-item :label="t('im.release.buildNumber')"><el-input-number v-model="releaseDialog.form.buildNumber" :min="0" /></el-form-item>
        <el-form-item :label="t('im.release.channel')" required>
          <el-select v-model="releaseDialog.form.channel">
            <el-option label="stable" value="stable" />
            <el-option label="beta" value="beta" />
            <el-option label="alpha" value="alpha" />
            <el-option label="canary" value="canary" />
            <el-option label="nightly" value="nightly" />
            <el-option label="internal" value="internal" />
            <el-option label="store" value="store" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('im.release.rollout')"><el-slider v-model="releaseDialog.form.rolloutPercent" :min="0" :max="100" /></el-form-item>
        <el-form-item :label="t('im.release.minOsVersion')"><el-input v-model="releaseDialog.form.minOsVersion" placeholder="Windows 10 / Android 8.0 / iOS 15" /></el-form-item>
        <el-form-item :label="t('im.release.minAppVersion')"><el-input v-model="releaseDialog.form.minAppVersion" placeholder="1.0.0" /></el-form-item>
        <el-form-item :label="t('im.release.force')"><el-switch v-model="releaseDialog.form.forceUpdate" /></el-form-item>
        <el-form-item :label="t('im.release.allowDowngrade')"><el-switch v-model="releaseDialog.form.allowDowngrade" /></el-form-item>
        <el-form-item :label="t('im.release.draftFlag')"><el-switch v-model="releaseDialog.form.draft" /></el-form-item>
        <el-form-item :label="t('im.release.prerelease')"><el-switch v-model="releaseDialog.form.prerelease" /></el-form-item>
        <el-form-item :label="t('im.release.publishTime')"><el-date-picker v-model="releaseDialog.form.publishTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" /></el-form-item>
        <el-form-item :label="t('im.release.expireTime')"><el-date-picker v-model="releaseDialog.form.expireTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" /></el-form-item>
        <el-form-item :label="t('im.release.sourceCodeUrl')" class="span-2"><el-input v-model="releaseDialog.form.sourceCodeUrl" /></el-form-item>
        <el-form-item :label="t('im.release.notes')" class="span-2"><el-input v-model="releaseDialog.form.releaseNotes" type="textarea" :rows="4" /></el-form-item>
        <el-form-item :label="t('im.release.grayStrategy')" class="span-2"><el-input v-model="releaseDialog.form.grayStrategy" type="textarea" :rows="3" placeholder='{"userIds":[10001],"regions":["CN"]}' /></el-form-item>
      </el-form>
    </AdminFormDialog>

    <AdminFormDialog v-model="uploadDialog.visible" :title="t('im.release.uploadPackage')" @confirm="submitUpload">
      <el-form :model="uploadDialog.form" label-width="120px" class="release-form">
        <el-form-item :label="t('im.release.platform')" required>
          <el-select v-model="uploadDialog.form.platform">
            <el-option label="generic" value="generic" />
            <el-option label="windows" value="windows" />
            <el-option label="macos" value="macos" />
            <el-option label="darwin" value="darwin" />
            <el-option label="linux" value="linux" />
            <el-option label="android" value="android" />
            <el-option label="ios" value="ios" />
            <el-option label="web" value="web" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('im.release.arch')">
          <el-select v-model="uploadDialog.form.arch">
            <el-option label="noarch" value="noarch" />
            <el-option label="universal" value="universal" />
            <el-option label="x86_64" value="x86_64" />
            <el-option label="aarch64" value="aarch64" />
            <el-option label="arm64" value="arm64" />
            <el-option label="armeabi-v7a" value="armeabi-v7a" />
            <el-option label="x86" value="x86" />
            <el-option label="armv7" value="armv7" />
          </el-select>
        </el-form-item>
        <el-form-item label="Target"><el-input v-model="uploadDialog.form.target" placeholder="android-arm64-v8a / ios-universal" /></el-form-item>
        <el-form-item :label="t('im.release.distributionType')">
          <el-select v-model="uploadDialog.form.distributionType">
            <el-option label="generic" value="generic" />
            <el-option label="tauri" value="tauri" />
            <el-option label="flutter" value="flutter" />
            <el-option label="desktop" value="desktop" />
            <el-option label="android" value="android" />
            <el-option label="ios" value="ios" />
            <el-option label="store" value="store" />
            <el-option label="enterprise" value="enterprise" />
            <el-option label="internal" value="internal" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('im.release.assetKind')">
          <el-select v-model="uploadDialog.form.assetKind">
            <el-option label="installer" value="installer" />
            <el-option label="mobile_package" value="mobile_package" />
            <el-option label="manifest" value="manifest" />
            <el-option label="updater" value="updater" />
            <el-option label="symbol" value="symbol" />
            <el-option label="source" value="source" />
            <el-option label="signature" value="signature" />
            <el-option label="other" value="other" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('im.release.variant')"><el-input v-model="uploadDialog.form.variant" placeholder="store / internal / enterprise" /></el-form-item>
        <el-form-item :label="t('im.release.packageType')"><el-input v-model="uploadDialog.form.packageType" placeholder="apk / aab / ipa / exe / dmg / msi / zip" /></el-form-item>
        <el-form-item :label="t('im.release.checksum')"><el-input v-model="uploadDialog.form.checksum" /></el-form-item>
        <el-form-item :label="t('im.release.signature')"><el-input v-model="uploadDialog.form.signature" /></el-form-item>
        <el-form-item :label="t('im.release.metadata')" class="span-2"><el-input v-model="uploadDialog.form.metadata" type="textarea" :rows="3" placeholder='{"minSdk":23,"track":"internal"}' /></el-form-item>
        <el-form-item :label="t('im.release.file')" required class="span-2">
          <el-upload :auto-upload="false" :limit="1" :on-change="onFileChange" :on-remove="onFileRemove">
            <el-button :icon="Upload">{{ t('im.release.selectFile') }}</el-button>
          </el-upload>
        </el-form-item>
      </el-form>
    </AdminFormDialog>

    <el-dialog v-model="assetDialog.visible" :title="t('im.release.assetDetail')" width="720px">
      <el-descriptions :column="2" border>
        <el-descriptions-item v-for="item in assetDetailItems" :key="item.label" :label="item.label" :span="item.span || 1">
          <span class="break-text">{{ item.value || '-' }}</span>
        </el-descriptions-item>
      </el-descriptions>
    </el-dialog>

    <el-dialog v-model="latestDialog.visible" :title="t('im.release.latest')" width="760px">
      <pre class="json-preview">{{ latestDialog.content }}</pre>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { Document, Plus, Refresh, Upload } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminFormDialog from '@/components/common/AdminFormDialog.vue'
import AdminMasterDetail from '@/components/common/AdminMasterDetail.vue'
import AdminTablePanel from '@/components/common/AdminTablePanel.vue'
import { imAdminApi, type AdminRecord } from '@/api'
import { normalizePageResult } from '@/utils/pagination'
import { formatBytes } from '@/utils/format'
import { useI18n } from 'vue-i18n'

const { t } = useI18n()
const route = useRoute()
const appKeyword = ref('')
const releaseTabs = ['versions', 'assets']
const routeTab = () => {
  const tab = route.meta?.tab
  return typeof tab === 'string' && releaseTabs.includes(tab) ? tab : 'versions'
}
const activeTab = ref(routeTab())
const selectedApp = ref<AdminRecord | null>(null)
const selectedRelease = ref<AdminRecord | null>(null)
const releaseQuery = reactive({ channel: 'stable' })

const appPage = reactive(normalizePageResult<AdminRecord>(null, { pageNum: 1, pageSize: 20 }))
const releasePage = reactive(normalizePageResult<AdminRecord>(null, { pageNum: 1, pageSize: 20 }))
const assetPage = reactive(normalizePageResult<AdminRecord>(null, { pageNum: 1, pageSize: 20 }))

const appDialog = reactive({ visible: false, form: {} as AdminRecord })
const releaseDialog = reactive({ visible: false, form: {} as AdminRecord })
const defaultUploadForm = () => ({
  platform: 'generic',
  arch: 'noarch',
  target: '',
  distributionType: 'generic',
  assetKind: 'installer',
  variant: '',
  packageType: '',
  checksum: '',
  signature: '',
  metadata: ''
})
const uploadDialog = reactive({ visible: false, file: null as File | null, form: defaultUploadForm() as AdminRecord })
const assetDialog = reactive({ visible: false, row: {} as AdminRecord })
const latestDialog = reactive({ visible: false, content: '' })

const assetDetailItems = computed(() => [
  { label: 'Target', value: assetDialog.row.target },
  { label: t('im.release.distributionType'), value: assetDialog.row.distributionType },
  { label: t('im.release.assetKind'), value: assetDialog.row.assetKind },
  { label: t('im.release.variant'), value: assetDialog.row.variant },
  { label: t('im.release.packageType'), value: assetDialog.row.packageType },
  { label: t('im.release.fileName'), value: assetDialog.row.fileName, span: 2 },
  { label: 'Bucket', value: assetDialog.row.bucketName },
  { label: 'Object Key', value: assetDialog.row.objectKey },
  { label: t('im.release.downloadUrl'), value: assetDialog.row.downloadUrl, span: 2 },
  { label: t('im.release.checksum'), value: assetDialog.row.checksum, span: 2 },
  { label: t('im.release.signature'), value: assetDialog.row.signature, span: 2 },
  { label: t('im.release.metadata'), value: assetDialog.row.metadata, span: 2 }
])

async function loadApps() {
  const raw = await imAdminApi.release.apps({ pageNum: 1, pageSize: 20, keyword: appKeyword.value })
  Object.assign(appPage, normalizePageResult(raw, { pageNum: 1, pageSize: 20 }))
  if (!selectedApp.value && appPage.records.length) {
    selectApp(appPage.records[0])
  }
}

async function loadReleases() {
  if (!selectedApp.value) return
  const raw = await imAdminApi.release.versions({ pageNum: 1, pageSize: 20, appId: selectedApp.value.id, channel: releaseQuery.channel })
  Object.assign(releasePage, normalizePageResult(raw, { pageNum: 1, pageSize: 20 }))
  selectedRelease.value = releasePage.records[0] || null
  await loadAssets()
}

async function loadAssets() {
  if (!selectedRelease.value) {
    Object.assign(assetPage, normalizePageResult(null, { pageNum: 1, pageSize: 20 }))
    return
  }
  const raw = await imAdminApi.release.assets({ pageNum: 1, pageSize: 50, releaseId: selectedRelease.value.id })
  Object.assign(assetPage, normalizePageResult(raw, { pageNum: 1, pageSize: 50 }))
}

function selectApp(row: AdminRecord | null) {
  if (!row) return
  selectedApp.value = row
  selectedRelease.value = null
  loadReleases()
}

function selectRelease(row: AdminRecord | null) {
  if (!row) return
  selectedRelease.value = row
  loadAssets()
}

function openAppDialog(row?: AdminRecord) {
  appDialog.form = { status: 1, appType: 'desktop', ...(row || {}) }
  appDialog.visible = true
}

async function submitApp() {
  await imAdminApi.release.appSave(appDialog.form)
  appDialog.visible = false
  await loadApps()
}

function openReleaseDialog(row?: AdminRecord) {
  if (!selectedApp.value) return
  releaseDialog.form = {
    appId: selectedApp.value.id,
    channel: releaseQuery.channel,
    releaseStatus: 0,
    draft: true,
    prerelease: false,
    forceUpdate: false,
    allowDowngrade: false,
    rolloutPercent: 100,
    ...(row || {})
  }
  releaseDialog.visible = true
}

async function submitRelease() {
  await imAdminApi.release.versionSave(releaseDialog.form)
  releaseDialog.visible = false
  await loadReleases()
}

async function changeReleaseStatus(row: AdminRecord, value: unknown) {
  await imAdminApi.release.versionStatus({ id: row.id, status: value })
  await loadReleases()
}

function openUploadDialog() {
  uploadDialog.form = defaultUploadForm()
  uploadDialog.file = null
  uploadDialog.visible = true
}

function onFileChange(file: { raw?: File }) {
  uploadDialog.file = file.raw || null
}

function onFileRemove() {
  uploadDialog.file = null
}

async function submitUpload() {
  if (!selectedApp.value || !selectedRelease.value || !uploadDialog.file) {
    ElMessage.warning(t('im.release.selectFile'))
    return
  }
  const form = new FormData()
  form.append('appId', String(selectedApp.value.id))
  form.append('releaseId', String(selectedRelease.value.id))
  form.append('platform', String(uploadDialog.form.platform))
  form.append('arch', String(uploadDialog.form.arch))
  form.append('target', String(uploadDialog.form.target || ''))
  form.append('distributionType', String(uploadDialog.form.distributionType || ''))
  form.append('assetKind', String(uploadDialog.form.assetKind || ''))
  form.append('variant', String(uploadDialog.form.variant || ''))
  form.append('packageType', String(uploadDialog.form.packageType || ''))
  form.append('checksum', String(uploadDialog.form.checksum || ''))
  form.append('signature', String(uploadDialog.form.signature || ''))
  form.append('metadata', String(uploadDialog.form.metadata || ''))
  form.append('file', uploadDialog.file)
  await imAdminApi.release.uploadAsset(form)
  uploadDialog.visible = false
  await loadAssets()
}

async function changeAssetStatus(row: AdminRecord, enabled: boolean | string | number) {
  await imAdminApi.release.assetStatus({ id: row.id, status: enabled ? 1 : 0 })
  await loadAssets()
}

async function removeAsset(row: AdminRecord) {
  await ElMessageBox.confirm(t('common.deleteConfirm'), t('common.warning'), { type: 'warning' })
  await imAdminApi.release.assetRemove(String(row.id))
  await loadAssets()
}

async function openAssetDialog(row: AdminRecord) {
  assetDialog.row = row
  assetDialog.visible = true
  if (!row.id) return
  try {
    const detail = await imAdminApi.release.assetDetail(String(row.id))
    assetDialog.row = { ...row, ...(detail || {}) }
  } catch {
    assetDialog.row = row
  }
}

async function previewLatest() {
  if (!selectedApp.value?.appCode) return
  const appCode = String(selectedApp.value.appCode)
  const [genericLatest, tauriLatestJson] = await Promise.allSettled([
    imAdminApi.release.latest(appCode, { channel: releaseQuery.channel }),
    imAdminApi.release.latestJson(appCode, releaseQuery.channel)
  ])
  latestDialog.content = JSON.stringify(
    {
      genericLatest: genericLatest.status === 'fulfilled' ? genericLatest.value : null,
      tauriLatestJson: tauriLatestJson.status === 'fulfilled' ? tauriLatestJson.value : null
    },
    null,
    2
  )
  latestDialog.visible = true
}

onMounted(loadApps)

watch(
  () => route.meta?.tab,
  () => {
    activeTab.value = routeTab()
  }
)
</script>

<style scoped>
.release-page {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
}

.release-page :deep(.admin-master-detail) {
  gap: 1px;
}

.release-pane {
  min-width: 0;
  min-height: 0;
  height: 100%;
  padding: 10px 16px 16px;
  border: 1px solid var(--app-border-light);
  border-radius: var(--app-radius-lg);
  background: var(--el-bg-color);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.pane-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
  flex-shrink: 0;
  margin-bottom: 10px;
}

.pane-title-block {
  min-width: 0;
}

.pane-title {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  color: var(--app-text);
  font-size: 14px;
  font-weight: 600;
  line-height: 24px;
  white-space: nowrap;
}

.pane-head h2 {
  margin: 0;
  color: var(--app-text);
  font-size: 14px;
  font-weight: 600;
  line-height: 24px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pane-head p,
.pane-head span {
  margin: 2px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.pane-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  flex: 1 1 auto;
  gap: 8px;
  min-width: 0;
}

.pane-actions .el-input {
  width: 180px;
}

.pane-head--stack {
  align-items: center;
}

.pane-actions--right {
  flex: 0 0 auto;
}

.release-pane--apps .pane-actions .el-input {
  flex: 1;
  width: auto;
}

.release-table {
  flex: 1;
  min-height: 0;
}

.release-pane--main .pane-actions {
  flex-shrink: 0;
}

.small-select {
  width: 112px;
}

.release-tabs {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.release-tabs :deep(.el-tabs__header) {
  margin-bottom: 10px;
}

.release-tabs :deep(.el-tabs__content) {
  flex: 1;
  min-height: 0;
}

.release-tabs :deep(.el-tab-pane) {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.asset-toolbar {
  height: 40px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-shrink: 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.release-form {
  display: grid;
  grid-template-columns: 1fr 1fr;
  column-gap: 18px;
}

.release-form .span-2 {
  grid-column: 1 / -1;
}

.json-preview {
  max-height: 520px;
  overflow: auto;
  padding: 14px;
  border-radius: 6px;
  background: #f7f8fa;
  font-size: 13px;
}

.break-text {
  word-break: break-all;
}
</style>
