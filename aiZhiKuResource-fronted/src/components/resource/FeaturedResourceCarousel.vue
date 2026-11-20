<template>
  <section class="hero" aria-label="今日精选">
    <template v-if="resources.length">
      <h1 class="hero-heading">AI 智库资源空间</h1>
      <div ref="track" class="hero-track" @scroll.passive="syncSelectedSlide">
        <article
          v-for="(resource, index) in resources"
          :key="resource.type + ':' + resource.id"
          class="hero-slide"
          :aria-hidden="index !== selectedSlide"
        >
          <img
            class="hero-cover"
            :src="resource.coverUrl"
            :loading="index === 0 ? 'eager' : 'lazy'"
            alt=""
            decoding="async"
            @error="hideBrokenCover"
          />
          <div class="hero-content">
            <p class="hero-label">今日精选</p>
            <h2>{{ resource.title }}</h2>
            <RouterLink
              :to="{ path: '/' + resource.type + '/' + resource.id, query: { from: 'home' } }"
              :tabindex="index === selectedSlide ? undefined : -1"
              class="hero-link"
            >
              查看资源 <RightOutlined aria-hidden="true" />
            </RouterLink>
          </div>
        </article>
      </div>

      <div v-if="resources.length > 1" class="hero-controls">
        <div class="hero-dots" role="group" aria-label="选择精选资源">
          <button
            v-for="(resource, index) in resources"
            :key="resource.type + ':' + resource.id"
            type="button"
            :aria-label="'第 ' + (index + 1) + ' 项：' + resource.title"
            :aria-current="index === selectedSlide ? 'true' : undefined"
            @click="selectSlide(index)"
          />
        </div>
        <div class="hero-arrows">
          <button type="button" aria-label="上一项精选" :disabled="selectedSlide === 0" @click="selectSlide(selectedSlide - 1)">
            <LeftOutlined aria-hidden="true" />
          </button>
          <button type="button" aria-label="下一项精选" :disabled="selectedSlide >= resources.length - 1" @click="selectSlide(selectedSlide + 1)">
            <RightOutlined aria-hidden="true" />
          </button>
        </div>
      </div>
    </template>

    <div v-else class="hero-slide">
      <div class="hero-content">
        <h1>AI 智库资源空间</h1>
        <button type="button" class="hero-link" @click="emit('browse')">浏览公共资源</button>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { LeftOutlined, RightOutlined } from '@ant-design/icons-vue'
import type { ResourceCardModel } from '@/types/resource'

const props = defineProps<{ resources: ResourceCardModel[] }>()
const emit = defineEmits<{ browse: [] }>()

const track = ref<HTMLElement>()
const selectedSlide = ref(0)

const syncSelectedSlide = () => {
  const viewport = track.value
  if (viewport?.clientWidth) {
    selectedSlide.value = Math.round(viewport.scrollLeft / viewport.clientWidth)
  }
}

const selectSlide = (index: number) => {
  const viewport = track.value
  if (viewport && index >= 0 && index < props.resources.length) {
    viewport.scrollTo({ left: viewport.clientWidth * index })
  }
}

const hideBrokenCover = (event: Event) => {
  (event.currentTarget as HTMLImageElement).hidden = true
}
</script>

<style scoped>
.hero {
  position: relative;
  overflow: hidden;
  border-radius: 20px;
  background: #294537;
  color: #fff;
}

.hero-track {
  display: flex;
  overflow-x: auto;
  overscroll-behavior-x: contain;
  scroll-behavior: smooth;
  scroll-snap-type: x mandatory;
  scrollbar-width: none;
}

.hero-slide {
  position: relative;
  isolation: isolate;
  display: flex;
  align-items: center;
  flex: 0 0 100%;
  min-width: 0;
  min-height: 200px;
  scroll-snap-align: start;
}

.hero-track .hero-slide {
  padding-bottom: 24px;
}

.hero-cover {
  position: absolute;
  inset: 0;
  z-index: -2;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center 48%;
}

.hero-track .hero-slide::after {
  position: absolute;
  z-index: -1;
  inset: 0;
  background:
    linear-gradient(0deg, rgba(15, 29, 21, 0.55), transparent 36%),
    linear-gradient(90deg, rgba(17, 34, 25, 0.92), rgba(17, 34, 25, 0.52) 52%, rgba(17, 34, 25, 0.1));
  content: '';
}

.hero-content {
  width: min(620px, 92%);
  padding: 22px clamp(16px, 4vw, 56px);
}

.hero-label {
  margin: 0 0 5px;
  color: #e0ece4;
  font-size: 13px;
  font-weight: 600;
}

.hero h1,
.hero h2 {
  display: -webkit-box;
  margin: 0 0 12px;
  overflow: hidden;
  overflow-wrap: anywhere;
  color: inherit;
  font-size: clamp(23px, 3vw, 36px);
  font-weight: 700;
  line-height: 1.22;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.hero .hero-heading {
  position: absolute;
  width: 1px;
  height: 1px;
  margin: 0;
  clip-path: inset(50%);
}

.hero-link {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 5px 9px;
  border: 1px solid rgba(255, 255, 255, 0.6);
  border-radius: 6px;
  background: rgba(12, 25, 18, 0.3);
  color: #fff;
  font-size: 13px;
  cursor: pointer;
}

.hero-link:hover {
  background: #fff;
  color: #294537;
}

.hero-controls {
  position: absolute;
  inset: auto clamp(12px, 4vw, 56px) 10px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  pointer-events: none;
}

.hero-dots,
.hero-arrows {
  display: flex;
  align-items: center;
  gap: 5px;
  pointer-events: auto;
}

.hero-controls button {
  display: grid;
  place-items: center;
  border: 0;
  color: #fff;
  cursor: pointer;
}

.hero-dots button {
  width: 18px;
  height: 26px;
  padding: 0;
  background: transparent;
}

.hero-dots button::before {
  width: 8px;
  height: 4px;
  border-radius: 4px;
  background: #e0ece4;
  opacity: 0.6;
  content: '';
}

.hero-dots button[aria-current='true']::before {
  width: 16px;
  background: #fff;
  opacity: 1;
}

.hero-arrows button {
  width: 34px;
  height: 34px;
  border-radius: 50%;
  background: rgba(15, 29, 21, 0.72);
}

.hero-arrows button:disabled {
  opacity: 0.45;
  cursor: default;
}

.hero button:focus-visible,
.hero-link:focus-visible {
  outline: 2px solid #fff;
  outline-offset: 2px;
}

@media (max-width: 620px) {
  .hero {
    border-radius: 12px;
  }

  .hero-slide {
    min-height: 158px;
  }

  .hero-track .hero-slide {
    padding-bottom: 32px;
  }

  .hero-content {
    padding-block: 15px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .hero-track {
    scroll-behavior: auto;
  }
}
</style>
