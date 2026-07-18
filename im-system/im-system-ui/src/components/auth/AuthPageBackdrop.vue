<template>
  <div
    class="auth-page"
    :class="{ 'auth-page--custom-bg': hasCustomBg }"
    :style="backgroundStyle"
  >
    <div v-if="!hasCustomBg" class="auth-page__decor" aria-hidden="true">
      <div class="auth-page__grid" />
      <div class="auth-page__blob auth-page__blob--1" />
      <div class="auth-page__blob auth-page__blob--2" />
      <div class="auth-page__blob auth-page__blob--3" />
      <svg class="auth-page__graph" viewBox="0 0 800 600" preserveAspectRatio="xMidYMid slice">
        <defs>
          <linearGradient id="auth-edge-grad" x1="0%" y1="0%" x2="100%" y2="0%">
            <stop offset="0%" stop-color="var(--app-primary)" stop-opacity="0.35" />
            <stop offset="100%" stop-color="var(--app-primary)" stop-opacity="0.05" />
          </linearGradient>
        </defs>
        <path
          class="auth-page__edge"
          d="M120 180 C 220 120, 280 240, 380 200 S 520 160, 620 220"
          fill="none"
          stroke="url(#auth-edge-grad)"
          stroke-width="2"
        />
        <path
          class="auth-page__edge auth-page__edge--dim"
          d="M180 380 C 280 320, 340 420, 440 360 S 580 300, 680 360"
          fill="none"
          stroke="url(#auth-edge-grad)"
          stroke-width="1.5"
        />
        <circle class="auth-page__node" cx="120" cy="180" r="10" />
        <circle class="auth-page__node" cx="380" cy="200" r="12" />
        <circle class="auth-page__node auth-page__node--accent" cx="620" cy="220" r="10" />
        <circle class="auth-page__node auth-page__node--dim" cx="180" cy="380" r="9" />
        <circle class="auth-page__node auth-page__node--dim" cx="440" cy="360" r="11" />
        <circle class="auth-page__node auth-page__node--dim" cx="680" cy="360" r="9" />
      </svg>
    </div>

    <div v-if="hasCustomBg" class="auth-page__overlay" aria-hidden="true" />

    <div class="auth-page__content">
      <slot />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, type StyleValue } from 'vue'

const props = defineProps<{
  backgroundStyle?: StyleValue
}>()

const hasCustomBg = computed(() => {
  if (!props.backgroundStyle || typeof props.backgroundStyle !== 'object' || Array.isArray(props.backgroundStyle)) {
    return false
  }
  return Boolean((props.backgroundStyle as Record<string, string>).backgroundImage)
})
</script>

<style lang="scss" scoped>
.auth-page {
  --auth-blob-1: rgba(64, 158, 255, 0.42);
  --auth-blob-2: rgba(99, 102, 241, 0.32);
  --auth-blob-3: rgba(56, 189, 248, 0.28);
  --auth-glass-bg: rgba(255, 255, 255, 0.72);
  --auth-glass-border: rgba(255, 255, 255, 0.55);
  --auth-glass-shadow: 0 16px 48px rgba(15, 23, 42, 0.1);

  position: relative;
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  background: var(--app-login-bg);
  padding: 24px;
}

html.dark .auth-page {
  --auth-blob-1: rgba(64, 158, 255, 0.22);
  --auth-blob-2: rgba(99, 102, 241, 0.18);
  --auth-blob-3: rgba(56, 189, 248, 0.14);
  --auth-glass-bg: rgba(29, 29, 29, 0.78);
  --auth-glass-border: rgba(255, 255, 255, 0.08);
  --auth-glass-shadow: 0 16px 48px rgba(0, 0, 0, 0.45);
}

.auth-page__decor {
  position: absolute;
  inset: 0;
  pointer-events: none;
  z-index: 0;
}

.auth-page__grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(var(--wf-canvas-grid) 1px, transparent 1px),
    linear-gradient(90deg, var(--wf-canvas-grid) 1px, transparent 1px);
  background-size: 32px 32px;
  mask-image: radial-gradient(ellipse 80% 70% at 50% 45%, #000 20%, transparent 75%);
}

.auth-page__blob {
  position: absolute;
  border-radius: 50%;
  filter: blur(72px);
  opacity: 0.85;
  animation: auth-blob-float 20s ease-in-out infinite alternate;
}

.auth-page__blob--1 {
  width: min(52vw, 420px);
  height: min(52vw, 420px);
  top: -8%;
  left: -6%;
  background: var(--auth-blob-1);
}

.auth-page__blob--2 {
  width: min(44vw, 360px);
  height: min(44vw, 360px);
  right: -4%;
  bottom: 8%;
  background: var(--auth-blob-2);
  animation-delay: -7s;
  animation-duration: 24s;
}

.auth-page__blob--3 {
  width: min(36vw, 280px);
  height: min(36vw, 280px);
  left: 38%;
  bottom: -10%;
  background: var(--auth-blob-3);
  animation-delay: -12s;
  animation-duration: 18s;
}

.auth-page__graph {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  opacity: 0.55;
}

.auth-page__edge {
  stroke-dasharray: 6 10;
  animation: auth-edge-flow 24s linear infinite;
}

.auth-page__edge--dim {
  opacity: 0.55;
  animation-duration: 32s;
  animation-direction: reverse;
}

.auth-page__node {
  fill: var(--app-primary-soft);
  stroke: var(--app-primary);
  stroke-width: 2;
  opacity: 0.7;
}

.auth-page__node--accent {
  fill: rgba(64, 158, 255, 0.2);
  opacity: 0.9;
}

.auth-page__node--dim {
  opacity: 0.45;
}

.auth-page__overlay {
  position: absolute;
  inset: 0;
  z-index: 0;
  background: linear-gradient(
    160deg,
    rgba(15, 23, 42, 0.35) 0%,
    rgba(15, 23, 42, 0.12) 45%,
    rgba(15, 23, 42, 0.4) 100%
  );
  pointer-events: none;
}

.auth-page__content {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  width: 100%;
}

.auth-page--custom-bg {
  background-size: cover;
  background-position: center;
  background-repeat: no-repeat;
}

:deep(.auth-glass-card) {
  --el-card-bg-color: var(--auth-glass-bg);
  --el-card-border-color: var(--auth-glass-border);

  width: min(420px, 100%);
  border-radius: 16px;
  border: 1px solid var(--auth-glass-border);
  background: var(--auth-glass-bg);
  backdrop-filter: blur(18px);
  -webkit-backdrop-filter: blur(18px);
  box-shadow: var(--auth-glass-shadow);
}

:deep(.auth-glass-card .el-card__body) {
  padding: 28px 28px 24px;
}

@keyframes auth-blob-float {
  0% {
    transform: translate(0, 0) scale(1);
  }
  50% {
    transform: translate(2.5%, -3%) scale(1.06);
  }
  100% {
    transform: translate(-2%, 2.5%) scale(0.96);
  }
}

@keyframes auth-edge-flow {
  to {
    stroke-dashoffset: -160;
  }
}

@media (prefers-reduced-motion: reduce) {
  .auth-page__blob,
  .auth-page__edge {
    animation: none;
  }
}
</style>
