<script setup lang="ts">
/**
 * @file app/pages/[slug]/project/[uuid].vue
 * @description Public project details page.
 * Ported from ForkMyFolio-frontend-vue/src/views/public/ProjectDetailsPage.vue.
 *
 * The Vue original resolves the project from the portfolio store (fetched by the
 * router guard) and falls back to a direct `GET /projects/{uuid}` API call. Here
 * the same two-step strategy runs inside one useAsyncData for SSR.
 */
import LoadingModal from '~/components/modals/LoadingModal.vue';
import { parseProjectImages, firstProjectImage } from '#shared/utils/projectImages';
import { projectFactRows } from '#shared/utils/projectFacts';

const route = useRoute();
const slug = route.params.slug as string;
// DEF-1: public analytics tracking (non-credential config; fails soft).
useAnalyticsTracking();
const uuid = route.params.uuid as string;

const { fetchJson } = useApi();

// --- Data (portfolio-first, single-project fallback — mirrors loadProject()) ---
// SEO v3.1.2: the handler now returns the profile/user alongside the project
// (from the SAME portfolio request it already made) so page metadata can be
// derived without any extra backend call. The fallback path (direct project
// fetch) has no profile — metadata falls back gracefully via the composable.
// FIX: the error ref is now named `error` (was `loadError`) — the template's
// error branch referenced `error`, which never existed, so the friendly error
// UI could not render.
const { data: result, pending, error, refresh } = await useAsyncData(
  `project-${slug}-${uuid}`,
  async () => {
    try {
      const portfolioData = await fetchJson<any>(`/portfolios/${slug}`);
      const found = portfolioData?.projects?.find((p: any) => p.uuid === uuid);
      if (found) {
        return {
          project: found,
          profile: portfolioData?.profile || null,
          user: portfolioData?.user || null,
        };
      }
      // Found portfolio but not the project — same message as the original.
      throw new Error(`Project with ID ${uuid} not found in this portfolio.`);
    } catch (e: any) {
      // Fallback logic remains the same as the Vue original.
      console.warn('[ProjectDetails] Falling back to direct API call.');
      try {
        const p = await fetchJson<any>(`/projects/${uuid}`);
        return { project: p, profile: null, user: null };
      } catch (fallbackErr: any) {
        console.error(`Failed to fetch project with UUID ${uuid}:`, fallbackErr);
        throw new Error(e?.message || 'An unexpected error occurred.');
      }
    }
  }
);

const project = computed(() => result.value?.project ?? null);

// §27f: optional attribute facts (status/period/license/ownership/stats).
const projectFacts = computed(() => (project.value ? projectFactRows(project.value) : []));

// §27e: multi-image hero carousel. imageUrl may carry several comma-separated
// URLs; the old code used the whole string as ONE background (blank hero).
const heroImages = computed(() =>
  project.value?.images?.length ? project.value.images : parseProjectImages(project.value?.imageUrl));
const heroIndex = ref(0);
watch(heroImages, () => { heroIndex.value = 0; });
const heroPrev = () => {
  heroIndex.value = (heroIndex.value - 1 + heroImages.value.length) % heroImages.value.length;
};
const heroNext = () => {
  heroIndex.value = (heroIndex.value + 1) % heroImages.value.length;
  restartHeroTimer();
};

// §27l: per-user autoplay (profile preference, default off). Play/pause
// buttons in the carousel + lightbox toggle locally regardless; the
// preference only decides the initial playing state.
const HERO_AUTOPLAY_MS = 4000;
const carouselAutoplay = computed(() => result.value?.profile?.isCarouselAutoRotate === true);
const heroPlaying = ref(false);
const lightboxPlaying = ref(false);
let heroTimer: ReturnType<typeof setInterval> | null = null;
let lightboxTimer: ReturnType<typeof setInterval> | null = null;
const stopHeroTimer = () => { if (heroTimer) { clearInterval(heroTimer); heroTimer = null; } };
const stopLightboxTimer = () => { if (lightboxTimer) { clearInterval(lightboxTimer); lightboxTimer = null; } };
const restartHeroTimer = () => {
  stopHeroTimer();
  if (heroPlaying.value && !lightboxOpen.value && heroImages.value.length > 1) {
    heroTimer = setInterval(() => {
      heroIndex.value = (heroIndex.value + 1) % heroImages.value.length;
    }, HERO_AUTOPLAY_MS);
  }
};
const restartLightboxTimer = () => {
  stopLightboxTimer();
  if (lightboxOpen.value && lightboxPlaying.value && lightboxImages.value.length > 1) {
    lightboxTimer = setInterval(() => {
      const n = lightboxImages.value.length;
      lightboxIndex.value = (lightboxIndex.value + 1) % n;
    }, HERO_AUTOPLAY_MS);
  }
};
const toggleHeroPlay = () => { heroPlaying.value = !heroPlaying.value; restartHeroTimer(); };
const toggleLightboxPlay = () => { lightboxPlaying.value = !lightboxPlaying.value; restartLightboxTimer(); };
onMounted(() => {
  heroPlaying.value = carouselAutoplay.value;
  restartHeroTimer();
});
onBeforeUnmount(() => { stopHeroTimer(); stopLightboxTimer(); });

// SEO v3.1.2: project-specific metadata (TDZ — must stay below the reactive
// declarations above; see usePortfolioSeo).
usePortfolioSeo({
  slug,
  section: 'project-details',
  portfolio: () => (result.value ? { profile: result.value.profile, user: result.value.user } : null),
  item: () => (project.value
    ? {
        title: project.value.title,
        description: project.value.description,
        image: firstProjectImage(project.value.imageUrl),
        mediaUrl: project.value.mediaUrl,
      }
    : null),
  httpErrorStatus: () => (error.value ? 404 : null),
});

// --- Rich Media Logic ---
const mediaType = computed(() => getMediaType(project.value?.mediaUrl || ''));
const embedUrl = computed(() => getEmbedUrl(project.value?.mediaUrl || '', true));

// §27f: clean fullscreen lightbox (no gradient overlay) for hero images /
// carousel images / embedded videos. Clicking the hero opens it; Esc or
// backdrop click closes; arrows/keys navigate multi-image sets.
const lightboxOpen = ref(false);
const lightboxIndex = ref(0);
const lightboxImages = computed(() =>
  mediaType.value === 'image' && project.value?.mediaUrl
    ? [project.value.mediaUrl]
    : heroImages.value,
);
const openLightbox = (index = 0) => {
  lightboxIndex.value = index;
  lightboxOpen.value = true;
  // §27l: start playing only when the owner's preference is on.
  lightboxPlaying.value = carouselAutoplay.value;
  restartHeroTimer();
  restartLightboxTimer();
};
const closeLightbox = () => {
  lightboxOpen.value = false;
  lightboxPlaying.value = false;
  stopLightboxTimer();
  restartHeroTimer();
};
const lightboxPrev = () => {
  const n = lightboxImages.value.length;
  if (n > 1) lightboxIndex.value = (lightboxIndex.value - 1 + n) % n;
  restartLightboxTimer();
};
const lightboxNext = () => {
  const n = lightboxImages.value.length;
  if (n > 1) lightboxIndex.value = (lightboxIndex.value + 1) % n;
  restartLightboxTimer();
};
const onLightboxKeydown = (e: KeyboardEvent) => {
  if (!lightboxOpen.value) return;
  if (e.key === 'Escape') closeLightbox();
  else if (e.key === 'ArrowLeft') lightboxPrev();
  else if (e.key === 'ArrowRight') lightboxNext();
};
onMounted(() => window.addEventListener('keydown', onLightboxKeydown));
onBeforeUnmount(() => window.removeEventListener('keydown', onLightboxKeydown));

// --- Share logic ---
const shareText = ref('Share Project');

const copyToClipboard = async () => {
  try {
    await navigator.clipboard.writeText(window.location.href);
    shareText.value = 'Copied!';
    setTimeout(() => {
      shareText.value = 'Share Project';
    }, 2000);
  } catch (err) {
    console.error('Failed to copy: ', err);
  }
};

const shareOnLinkedIn = () => {
  const url = encodeURIComponent(window.location.href);
  window.open(`https://www.linkedin.com/sharing/share-offsite/?url=${url}`, '_blank');
};

const retryLoad = () => {
  refresh();
};
</script>

<template>
  <!-- The root element correctly uses the global animated background class -->
  <div class="project-details-page">
    <LoadingModal :visible="pending" class="glass-modal"/>

    <!-- Skeleton Loader with new glass styles -->
    <div v-if="pending">
      <div class="hero-image-container skeleton-line"></div>
      <div class="container content-container">
        <div class="card glass-card glass-card-floating p-4 p-md-5">
          <!-- ... skeleton content ... -->
        </div>
      </div>
    </div>

    <!-- Error state with glassmorphic styling -->
    <div v-else-if="error" class="container py-5">
      <div class="glass-card mx-auto p-5 text-center" style="max-width: 600px;">
        <AlertTriangle class="text-warning display-4 mb-3" />
        <h3 class="glass-title mb-3">Oops! Something went wrong</h3>
        <p class="glass-description mb-4">{{ (error as any)?.message || 'Failed to load project details.' }}</p>
        <button class="btn glass-btn-primary" @click="retryLoad">
          <RefreshCw class="me-2" /> Try Again
        </button>
      </div>
    </div>

    <div v-else-if="project">
      <!-- Media Section (Video/Hero) -->
      <div class="hero-media-container animate-fade-in">
        <div v-if="mediaType === 'youtube' || mediaType === 'vimeo'" class="ratio ratio-16x9 media-embed-wrapper w-100 position-relative">
          <iframe
            :src="embedUrl"
            allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share"
            allowfullscreen
            loading="lazy"
            class="glass-iframe"
            title="Project Video"
          ></iframe>
          <button type="button" class="lightbox-expand-btn" data-testid="lightbox-open-video" aria-label="View video fullscreen" @click.stop="openLightbox(0)">
            <Maximize2 style="width: 18px; height: 18px;" />
          </button>
        </div>
        <div v-else-if="mediaType === 'video'" class="ratio ratio-16x9 media-embed-wrapper position-relative">
          <video :src="project.mediaUrl" controls autoplay muted class="glass-video"></video>
          <button type="button" class="lightbox-expand-btn" data-testid="lightbox-open-video" aria-label="View video fullscreen" @click.stop="openLightbox(0)">
            <Maximize2 style="width: 18px; height: 18px;" />
          </button>
        </div>
        <div v-else-if="mediaType === 'image'" class="media-embed-wrapper cursor-zoom-in" style="height: 50vh;" @click="openLightbox(0)">
          <img :src="project.mediaUrl" alt="Project Media" class="glass-iframe" style="object-fit: contain;">
        </div>
        <div v-else-if="heroImages.length > 1" class="hero-image-bg" data-testid="hero-carousel" @mouseenter="stopHeroTimer" @mouseleave="restartHeroTimer">
          <div class="hero-overlay"></div>
          <img :src="heroImages[heroIndex]" alt="Project image" class="hero-carousel-img cursor-zoom-in" @click="openLightbox(heroIndex)">
          <button type="button" class="hero-nav-btn hero-nav-prev" data-testid="hero-prev" aria-label="Previous image" @click="heroPrev">
            <ChevronLeft style="width: 20px; height: 20px;" />
          </button>
          <button type="button" class="hero-nav-btn hero-nav-next" data-testid="hero-next" aria-label="Next image" @click="heroNext">
            <ChevronRight style="width: 20px; height: 20px;" />
          </button>
          <div class="hero-dots">
            <button
              v-for="(img, idx) in heroImages"
              :key="idx"
              type="button"
              class="hero-dot"
              :class="{ active: idx === heroIndex }"
              :aria-label="`Show image ${idx + 1}`"
              @click="heroIndex = idx"
            />
          </div>
          <button type="button" class="hero-play-btn" data-testid="hero-play-pause" :aria-label="heroPlaying ? 'Pause slideshow' : 'Play slideshow'" @click.stop="toggleHeroPlay">
            <Pause v-if="heroPlaying" style="width: 16px; height: 16px;" />
            <Play v-else style="width: 16px; height: 16px;" />
          </button>
          <span class="hero-counter">{{ heroIndex + 1 }} / {{ heroImages.length }}</span>
        </div>
        <div v-else :style="{ backgroundImage: `url(${heroImages[0] || ''})` }" class="hero-image-bg" :class="{ 'cursor-zoom-in': heroImages.length }" @click="heroImages.length && openLightbox(0)">
          <div class="hero-overlay"></div>
        </div>
      </div>

      <div class="container content-container">
        <!-- Main Content Card -->
        <div
          class="card glass-card glass-card-floating p-4 p-md-5 animate-fade-in-up interactive-card-lift interactive-card-shadow-primary">
          <!-- Header -->
          <div class="text-center mb-4">
            <h1 class="display-4 fw-bold glass-title">{{ project.title }}</h1>
          </div>

          <!-- Tech Stack -->
          <div v-if="project.skills && project.skills.length"
               class="text-center mb-4 d-flex flex-wrap justify-content-center gap-2">
            <SkillBadge
              v-for="skill in project.skills"
              :key="skill.skillId"
              :skill="skill"
              class="tech-badge"
            />
          </div>

          <!-- Description -->
          <div class="project-description mb-5">
            <p class="glass-description">{{ project.description }}</p>

            <!-- Phase 7.4 §6: structured key features (fallback = description only) -->
            <ul v-if="project.keyFeatures && project.keyFeatures.length"
                class="key-features-list glass-description text-start">
              <li v-for="(feature, fi) in project.keyFeatures" :key="'kf-' + fi">
                {{ feature }}
              </li>
            </ul>
          </div>

          <!-- §27f Project facts (only attributes the owner set) -->
          <div v-if="projectFacts.length" class="project-facts mb-4 text-start w-100" data-testid="project-facts">
            <div class="row small">
              <div v-for="fact in projectFacts" :key="fact.label" class="col-md-6 mb-2">
                <div class="text-muted text-uppercase" style="font-size: 0.7rem; letter-spacing: 0.04em;">{{ fact.label }}</div>
                <div class="fw-semibold">
                  <a v-if="fact.href" :href="fact.href" target="_blank" rel="noopener noreferrer">{{ fact.value }}</a>
                  <template v-else>{{ fact.value }}</template>
                </div>
              </div>
            </div>
          </div>

          <!-- Links Section -->
          <div class="d-flex flex-wrap justify-content-center gap-3 mb-5">
            <a v-if="project.liveUrl" :href="project.liveUrl"
               class="btn glass-btn-primary btn-lg interactive-lift"
               target="_blank">
              <ExternalLink class="me-2" /> Live Demo
            </a>
            <a v-if="project.repoUrl" :href="project.repoUrl"
               class="btn glass-btn btn-lg interactive-lift"
               target="_blank">
              <Github class="me-2" /> Source Code
            </a>
            <a v-if="project.blogPostUrl" :href="project.blogPostUrl"
               class="btn glass-btn btn-lg interactive-lift"
               target="_blank" rel="noopener noreferrer" data-testid="blog-post-link">
              <BookOpen class="me-2" /> Read the Write-up
            </a>
            <!-- LinkedIn Share Button -->
            <button class="btn glass-btn btn-lg interactive-lift" @click="shareOnLinkedIn">
              <Linkedin class="me-2" /> Share on LinkedIn
            </button>
            <!-- Generic Share Button -->
            <button class="btn glass-btn btn-lg interactive-lift" @click="copyToClipboard">
              <Share2 class="me-2" /> {{ shareText }}
            </button>
          </div>

          <div class="text-center">
            <NuxtLink :to="`/${slug}/projects`" class="btn btn-link glass-subtitle">
              <ArrowLeft class="me-1" /> Back to All Projects
            </NuxtLink>
          </div>
        </div>
      </div>
    </div>

    <!-- Not Found state with glassmorphic styling -->
    <div v-else-if="!pending" class="container py-5">
      <!-- ... not found content ... -->
    </div>

    <!-- §27f: clean fullscreen lightbox — media only, no gradient overlay -->
    <div v-if="lightboxOpen" class="project-lightbox" data-testid="project-lightbox" role="dialog" aria-modal="true" aria-label="Project media viewer" @click.self="closeLightbox">
      <button type="button" class="lightbox-close-btn" data-testid="lightbox-close" aria-label="Close viewer" @click="closeLightbox">
        <X style="width: 22px; height: 22px;" />
      </button>

      <template v-if="mediaType === 'youtube' || mediaType === 'vimeo'">
        <iframe
          :src="embedUrl"
          allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share"
          allowfullscreen
          class="lightbox-frame"
          title="Project Video"
        ></iframe>
      </template>
      <template v-else-if="mediaType === 'video'">
        <video :src="project?.mediaUrl" controls autoplay class="lightbox-frame"></video>
      </template>
      <template v-else>
        <img :src="lightboxImages[lightboxIndex]" alt="Project image" class="lightbox-img">
        <template v-if="lightboxImages.length > 1">
          <button type="button" class="lightbox-nav-btn lightbox-nav-prev" data-testid="lightbox-prev" aria-label="Previous image" @click.stop="lightboxPrev">
            <ChevronLeft style="width: 24px; height: 24px;" />
          </button>
          <button type="button" class="lightbox-nav-btn lightbox-nav-next" data-testid="lightbox-next" aria-label="Next image" @click.stop="lightboxNext">
            <ChevronRight style="width: 24px; height: 24px;" />
          </button>
          <button type="button" class="lightbox-play-btn" data-testid="lightbox-play-pause" :aria-label="lightboxPlaying ? 'Pause slideshow' : 'Play slideshow'" @click.stop="toggleLightboxPlay">
            <Pause v-if="lightboxPlaying" style="width: 20px; height: 20px;" />
            <Play v-else style="width: 20px; height: 20px;" />
          </button>
          <span class="lightbox-counter">{{ lightboxIndex + 1 }} / {{ lightboxImages.length }}</span>
        </template>
      </template>
    </div>

  </div>
</template>

<script lang="ts">
/**
 * Icons and components ported from ProjectDetailsPage.vue (lucide-vue-next).
 */
import SkillBadge from '~/components/SkillBadge.vue';
import { AlertTriangle, RefreshCw, ExternalLink, Github, Linkedin, Share2, ArrowLeft, ChevronLeft, ChevronRight, BookOpen, Maximize2, X, Play, Pause } from 'lucide-vue-next';

export default {
  components: {
    SkillBadge,
    AlertTriangle,
    RefreshCw,
    ExternalLink,
    Github,
    Linkedin,
    Share2,
    ArrowLeft,
    ChevronLeft,
    ChevronRight,
    BookOpen,
    Maximize2,
    X,
  },
};
</script>

<style scoped>
/* --- Local styles remain the same, but badge styles are now in the component --- */
.project-details-page {
  overflow-x: hidden;
  padding-bottom: 5rem;
}

.hero-media-container {
  min-height: 50vh;
  position: relative;
  background-color: var(--bs-black); /* Fallback for videos */
  overflow: hidden;
}

.hero-image-bg {
  height: 50vh;
  background-size: cover;
  background-position: center;
  position: relative;
}

/* §27e hero carousel (multi-image imageUrl) */
.hero-carousel-img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.hero-nav-btn {
  position: absolute;
  top: 50%;
  transform: translateY(-50%);
  z-index: 3;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.35);
  background: rgba(0, 0, 0, 0.45);
  color: #fff;
  cursor: pointer;
}
.hero-nav-prev { left: 16px; }
.hero-nav-next { right: 16px; }
.hero-dots {
  position: absolute;
  bottom: 14px;
  left: 50%;
  transform: translateX(-50%);
  display: flex;
  gap: 8px;
  z-index: 3;
}
.hero-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  border: none;
  background: rgba(255, 255, 255, 0.45);
  cursor: pointer;
  padding: 0;
}
.hero-dot.active { background: #fff; }
.hero-counter {
  position: absolute;
  bottom: 12px;
  right: 16px;
  z-index: 3;
  color: #fff;
  font-size: 0.85rem;
  background: rgba(0, 0, 0, 0.45);
  padding: 2px 10px;
  border-radius: 999px;
}
/* §27l: autoplay play/pause (hero bottom-left; mirrors nav-btn chrome) */
.hero-play-btn {
  position: absolute;
  bottom: 12px;
  left: 16px;
  z-index: 3;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.35);
  background: rgba(0, 0, 0, 0.45);
  color: #fff;
  cursor: pointer;
}
.lightbox-play-btn {
  position: absolute;
  bottom: 20px;
  left: 16px;
  z-index: 3;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.35);
  background: rgba(0, 0, 0, 0.45);
  color: #fff;
  cursor: pointer;
}

/* §27f: clean fullscreen lightbox — media only, no overlay chrome */
.project-lightbox {
  position: fixed;
  inset: 0;
  z-index: 2000;
  background: rgba(0, 0, 0, 0.94);
  display: flex;
  align-items: center;
  justify-content: center;
}
.lightbox-img {
  max-width: 96vw;
  max-height: 92vh;
  object-fit: contain;
}
.lightbox-frame {
  width: min(1100px, 96vw);
  aspect-ratio: 16 / 9;
  max-height: 92vh;
  border: none;
}
.lightbox-close-btn {
  position: absolute;
  top: 16px;
  right: 16px;
  z-index: 3;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.35);
  background: rgba(0, 0, 0, 0.5);
  color: #fff;
  cursor: pointer;
}
.lightbox-nav-btn {
  position: absolute;
  top: 50%;
  transform: translateY(-50%);
  z-index: 3;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 48px;
  height: 48px;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.35);
  background: rgba(0, 0, 0, 0.5);
  color: #fff;
  cursor: pointer;
}
.lightbox-nav-prev { left: 16px; }
.lightbox-nav-next { right: 16px; }
.lightbox-counter {
  position: absolute;
  bottom: 18px;
  left: 50%;
  transform: translateX(-50%);
  color: #fff;
  font-size: 0.9rem;
  background: rgba(0, 0, 0, 0.5);
  padding: 3px 12px;
  border-radius: 999px;
}
.lightbox-expand-btn {
  position: absolute;
  top: 12px;
  right: 12px;
  z-index: 3;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.35);
  background: rgba(0, 0, 0, 0.5);
  color: #fff;
  cursor: pointer;
}
.cursor-zoom-in { cursor: zoom-in; }

.media-embed-wrapper {
  max-height: 70vh; /* Don't take up too much vertical space */
  margin: 0 auto;
}

.glass-iframe, .glass-video {
  width: 100%;
  height: 100%;
  border: none;
  border-bottom: 1px solid rgba(var(--bs-body-color-rgb), 0.1);
}

.hero-overlay {
  position: absolute;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
  background: linear-gradient(to top, var(--bs-body-bg) 5%, rgba(var(--bs-body-bg-rgb), 0.5) 100%);
}

.content-container {
  margin-top: -15vh;
  position: relative;
  z-index: 2;
}

.project-description {
  font-size: 1.1rem;
  line-height: 1.8;
  white-space: pre-wrap;
}

/* --- Phase 7.4 §6: structured key features ---
   §27k: full-width left-aligned (was max-width:720px + mx-auto — a narrow
   centred column floating mid-page that read as a layout bug). */
.key-features-list {
  list-style: none;
  padding-left: 1.5rem;
}

.key-features-list li {
  position: relative;
  margin-bottom: 0.35rem;
}

.key-features-list li::before {
  content: '–';
  position: absolute;
  left: -1.2rem;
  color: var(--bs-primary);
}

.animate-fade-in {
  animation: fadeIn 1s ease-out forwards;
}

.animate-fade-in-up {
  opacity: 0;
  animation: fadeInUp 0.8s ease-out 0.2s forwards;
}

/* Overriding the component's margin for this specific layout */
.tech-badge {
  margin-right: 0.5rem;
  margin-bottom: 0.5rem;
}
</style>
