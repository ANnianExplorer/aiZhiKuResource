import { message } from 'ant-design-vue'

export const showComingSoon = (featureName = '该功能') => {
  message.info(`${featureName}待开发`)
}

export const isFeatureReady = (featureKey: string) => {
  const readyFeatures = new Set(['picture', 'document' /* 'video' */])
  return readyFeatures.has(featureKey)
}
