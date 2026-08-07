import { message } from 'ant-design-vue'
import { RESOURCE_TYPE } from '@/constants/resource'

export const showComingSoon = (featureName = '该功能') => {
  message.info(`${featureName}待开发`)
}

export const isFeatureReady = (featureKey: string) => {
  const readyFeatures = new Set([RESOURCE_TYPE.PICTURE, RESOURCE_TYPE.DOCUMENT, RESOURCE_TYPE.VIDEO])
  return readyFeatures.has(featureKey)
}
