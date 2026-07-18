import type { FormItemRule } from 'element-plus'
import { i18n } from '@/i18n'

export function requiredRule(fieldLabel: string, trigger: 'blur' | 'change' = 'blur'): FormItemRule {
  return {
    required: true,
    message: i18n.global.t('validation.required', { field: fieldLabel }),
    trigger
  }
}

export function emailRule(trigger: 'blur' | 'change' = 'blur'): FormItemRule {
  return {
    type: 'email',
    message: i18n.global.t('validation.email'),
    trigger
  }
}

export function minLengthRule(fieldLabel: string, min: number, trigger: 'blur' | 'change' = 'blur'): FormItemRule {
  return {
    min,
    message: i18n.global.t('validation.minLength', { field: fieldLabel, min }),
    trigger
  }
}
