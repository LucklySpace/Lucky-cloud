import type { FormInstance } from 'element-plus'

/** 校验 Element Plus 表单；失败时在表单项下展示错误，不弹全局 toast */
export async function validateForm(formRef: FormInstance | undefined): Promise<boolean> {
  if (!formRef) {
    return false
  }
  try {
    await formRef.validate()
    return true
  } catch {
    return false
  }
}
