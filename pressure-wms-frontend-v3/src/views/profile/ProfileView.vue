<template>
  <div class="profile-page">
    <!-- 上方：个人信息 -->
    <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <span>个人信息</span>
            <el-button v-if="!isEditing" type="primary" size="small" @click="startEdit">编辑资料</el-button>
            <div v-else class="edit-actions">
              <el-button size="small" @click="cancelEdit">取消</el-button>
              <el-button type="primary" size="small" :loading="savingProfile" @click="handleSaveProfile">保存</el-button>
            </div>
          </div>
        </template>

        <div class="profile-top">
          <el-avatar :size="60" class="profile-avatar">
            {{ (userInfo.realName || userInfo.username || 'U').slice(0, 1).toUpperCase() }}
          </el-avatar>
          <div>
            <div class="profile-name">{{ userInfo.realName || userInfo.username || '-' }}</div>
            <div class="profile-role">{{ roleText }}</div>
          </div>
        </div>

        <el-descriptions :column="2" border class="profile-desc">
          <el-descriptions-item label="用户名">{{ userInfo.username || '-' }}</el-descriptions-item>
          <el-descriptions-item label="真实姓名">
            <el-input v-if="isEditing" v-model="editForm.realName" size="small" style="width: 180px" />
            <span v-else>{{ userInfo.realName || '-' }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="工号">{{ userInfo.employeeNo || '-' }}</el-descriptions-item>
          <el-descriptions-item label="所属部门">{{ userInfo.deptName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="手机号">
            <el-input v-if="isEditing" v-model="editForm.phone" size="small" style="width: 180px" />
            <span v-else>{{ userInfo.phone || '-' }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="邮箱">
            <el-input v-if="isEditing" v-model="editForm.email" size="small" style="width: 200px" />
            <span v-else>{{ userInfo.email || '-' }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="角色">{{ roleText }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="userInfo.status === 1 ? 'success' : 'danger'" size="small">
              {{ userInfo.status === 1 ? '启用' : '禁用' }}
            </el-tag>
          </el-descriptions-item>
        </el-descriptions>
      </el-card>

    <!-- 下方：修改密码 -->
    <el-card shadow="never">
      <template #header><span>修改密码</span></template>
      <el-form ref="pwdRef" :model="pwdForm" :rules="pwdRules" label-width="85px" style="max-width: 460px">
        <el-form-item label="旧密码" prop="oldPassword">
          <el-input v-model="pwdForm.oldPassword" type="password" show-password placeholder="请输入旧密码" />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="pwdForm.newPassword" type="password" show-password placeholder="至少 6 位" />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input v-model="pwdForm.confirmPassword" type="password" show-password placeholder="再次输入新密码" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="savingPwd" @click="handleSavePwd">确 定</el-button>
          <el-button @click="resetPwdForm">重 置</el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getProfileApi, updateSelfProfileApi, updateSelfPasswordApi } from '@/api/auth'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()

const isEditing = ref(false)
const savingProfile = ref(false)
const savingPwd = ref(false)
const pwdRef = ref(null)

const userInfo = reactive({
  username: '',
  realName: '',
  employeeNo: '',
  deptName: '',
  phone: '',
  email: '',
  status: 1,
  roles: []
})

const editForm = reactive({
  realName: '',
  phone: '',
  email: ''
})

const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const roleMap = {
  admin: '系统管理员',
  warehouse_admin: '仓库管理员',
  storekeeper: '仓库管理员',
  purchaser: '采购员',
  qc_inspector: '质检员',
  employee: '普通员工'
}
const roleText = computed(() => {
  const roles = userInfo.roles?.length ? userInfo.roles : (userStore.roles || [])
  return roles.length ? roles.map(r => roleMap[r] || r).join('、') : '暂无角色'
})

const pwdRules = {
  oldPassword: [{ required: true, message: '请输入旧密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, message: '密码长度至少 6 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_, val, cb) => {
        if (val !== pwdForm.newPassword) cb(new Error('两次输入的密码不一致'))
        else cb()
      },
      trigger: 'blur'
    }
  ]
}

async function loadProfile() {
  const res = await getProfileApi().catch(() => ({ data: {} }))
  const d = res.data || {}
  userInfo.username = d.username || userStore.username || ''
  userInfo.realName = d.realName || userStore.realName || ''
  userInfo.employeeNo = d.employeeNo || ''
  userInfo.deptName = d.deptName || ''
  userInfo.phone = d.phone || ''
  userInfo.email = d.email || ''
  userInfo.status = d.status ?? 1
  userInfo.roles = Array.isArray(d.roles) ? d.roles : (userStore.roles || [])
}

function startEdit() {
  editForm.realName = userInfo.realName
  editForm.phone = userInfo.phone
  editForm.email = userInfo.email
  isEditing.value = true
}

function cancelEdit() {
  isEditing.value = false
}

async function handleSaveProfile() {
  savingProfile.value = true
  try {
    await updateSelfProfileApi({
      realName: editForm.realName,
      phone: editForm.phone,
      email: editForm.email
    })
    userInfo.realName = editForm.realName
    userInfo.phone = editForm.phone
    userInfo.email = editForm.email
    userStore.realName = editForm.realName || userStore.realName
    isEditing.value = false
    ElMessage.success('个人资料已更新')
  } catch (_) {
    // handled by interceptor
  } finally {
    savingProfile.value = false
  }
}

async function handleSavePwd() {
  const valid = await pwdRef.value?.validate().catch(() => false)
  if (!valid) return
  savingPwd.value = true
  try {
    await updateSelfPasswordApi({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword
    })
    ElMessage.success('密码修改成功，请重新登录')
    await userStore.logout()
    router.replace('/login')
  } catch (_) {
    // handled by interceptor
  } finally {
    savingPwd.value = false
  }
}

function resetPwdForm() {
  pwdRef.value?.resetFields()
}

onMounted(loadProfile)
</script>

<style scoped lang="scss">
.profile-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.edit-actions {
  display: flex;
  gap: 8px;
}
.profile-top {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 18px;
}
.profile-avatar {
  background: #2c4a63;
  color: #fff;
  font-size: 22px;
  font-weight: 700;
}
.profile-name {
  font-size: 18px;
  font-weight: 700;
  color: #1f3548;
}
.profile-role {
  font-size: 13px;
  color: #6b778c;
  margin-top: 2px;
}
</style>
