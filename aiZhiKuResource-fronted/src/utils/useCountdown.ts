import { ref, computed, onUnmounted } from 'vue'

/**
 * 倒计时 Composable
 *
 * @param options.seconds    默认倒计时秒数（默认 60）
 * @param options.onFinish   倒计时归零时的回调（可选）
 *
 * @example
 * // 验证码倒计时
 * const { countdown, start, isRunning } = useCountdown()
 * start()
 *
 * // 二维码过期倒计时
 * const { countdown, start } = useCountdown({ onFinish: () => status.value = 'expired' })
 * start()
 */
export function useCountdown(options?: { seconds?: number; onFinish?: () => void }) {
  const defaultSeconds = options?.seconds ?? 60
  const onFinish = options?.onFinish

  const countdown = ref(0)
  let timer: ReturnType<typeof setInterval> | null = null

  const isRunning = computed(() => countdown.value > 0)

  const stop = () => {
    if (timer) {
      clearInterval(timer)
      timer = null
    }
    countdown.value = 0
  }

  const start = (seconds = defaultSeconds) => {
    stop()
    countdown.value = seconds
    timer = setInterval(() => {
      countdown.value--
      if (countdown.value <= 0) {
        stop()
        onFinish?.()
      }
    }, 1000)
  }

  // 组件销毁时自动清理
  onUnmounted(stop)

  return { countdown, start, stop, isRunning }
}
