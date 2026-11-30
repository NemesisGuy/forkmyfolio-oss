<template>
  <div class="presentation-page py-5 flex-grow-1">
    <div class="container">
      <div class="text-center mb-4">
        <h2 class="display-6 glass-text">Presentation</h2>
        <p class="lead glass-subtitle mb-2">
          One profile, three independently configured formats.
        </p>
        <p class="text-muted small mb-0">
          Section visibility/order and item visibility are stored separately for
          Website, Brief CV and Full CV. Changing one never changes another.
        </p>
      </div>

      <LoadingModal :visible="isLoading"/>

      <div v-if="error" class="alert alert-danger" role="alert">
        {{ error.message }}
      </div>

      <div
        v-if="isDirty"
        class="alert alert-warning unsaved-banner d-flex flex-wrap justify-content-between align-items-center"
        data-testid="unsaved-banner"
        role="status"
      >
        <span>
          <strong>Unsaved changes.</strong> PDF previews show your draft; save to
          make it permanent. The website preview shows the saved public page.
        </span>
        <button class="btn btn-sm btn-outline-secondary mt-2 mt-sm-0" type="button" @click="reset">
          Discard changes
        </button>
      </div>

      <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
        <ul aria-label="Presentation format" class="nav nav-tabs" role="tablist">
          <li v-for="tab in TABS" :key="tab.value" class="nav-item" role="presentation">
            <button
              :aria-selected="activeTab === tab.value"
              :class="['nav-link', {active: activeTab === tab.value}]"
              :data-format="tab.value"
              type="button"
              role="tab"
              @click="selectTab(tab.value)"
            >
              {{ tab.label }}
            </button>
          </li>
        </ul>
        <div class="btn-group">
          <button class="btn btn-outline-primary" type="button" @click="openPreview">
            Preview
          </button>
          <button
            :disabled="!isDirty || isSaving"
            class="btn btn-primary"
            type="button"
            @click="handleSave"
          >
            {{ isSaving ? 'Saving…' : 'Save' }}
          </button>
        </div>
      </div>

      <div v-show="activeTab === 'WEBSITE'">
        <PresentationFormatPanel
          format="WEBSITE"
          :items="items"
          :sections="formats.WEBSITE.sections"
          :disabled="isSaving"
          @update:sections="onSectionsUpdate"
          @update:items="onItemsUpdate"
        />
      </div>
      <div v-show="activeTab === 'BRIEF'">
        <PresentationFormatPanel
          format="BRIEF"
          :items="items"
          :sections="formats.BRIEF.sections"
          :mode="formats.BRIEF.mode"
          :pdf-template="formats.BRIEF.pdfTemplate"
          :disabled="isSaving"
          @update:sections="onSectionsUpdate"
          @update:items="onItemsUpdate"
        />
      </div>
      <div v-show="activeTab === 'FULL'">
        <PresentationFormatPanel
          format="FULL"
          :items="items"
          :sections="formats.FULL.sections"
          :mode="formats.FULL.mode"
          :pdf-template="formats.FULL.pdfTemplate"
          :disabled="isSaving"
          @update:sections="onSectionsUpdate"
          @update:items="onItemsUpdate"
        />
      </div>
    </div>

    <PreviewDialog
      :visible="showPreview"
      :format="activeTab"
      :slug="slug"
      :draft="isDirty"
      :draft-config="isDirty ? { formats, items } : null"
      @close="showPreview = false"
      @update:format="activeTab = $event"
    />
    <SuccessModal
      :visible="showSuccessModal"
      message="Your presentation settings have been saved."
      title="Presentation Saved"
      @close="showSuccessModal = false"
    />
    <ErrorModal
      :message="saveErrorMessage"
      :visible="showErrorModal"
      title="Save Failed"
      @close="showErrorModal = false"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import PresentationFormatPanel from '@/components/presentation/PresentationFormatPanel.vue';
import PreviewDialog from '@/components/presentation/PreviewDialog.vue';
import LoadingModal from '@/components/common/modals/LoadingModal.vue';
import SuccessModal from '@/components/common/modals/SuccessModal.vue';
import ErrorModal from '@/components/common/modals/ErrorModal.vue';
import { usePresentationConfig } from '@/composables/usePresentationConfig';
import { authService } from '@/services/authService';
import type { User } from '@/types';
import type {
  PresentationFormat,
  PresentationItemVisibility,
  PresentationSection,
} from '@/services/api/presentation.types';

const props = defineProps<{ slug?: string }>();

const route = useRoute();
const router = useRouter();

const TABS = [
  { value: 'WEBSITE', label: 'Online Portfolio' },
  { value: 'BRIEF', label: 'Brief CV' },
  { value: 'FULL', label: 'Full CV' },
] as const;

const TAB_ROUTE_NAMES: Record<PresentationFormat, string> = {
  WEBSITE: 'presentation-website',
  BRIEF: 'presentation-brief',
  FULL: 'presentation-full',
};

const slug = computed(() =>
  props.slug
  || String(route?.params?.slug ?? '')
  || (authService.user.value as User | null)?.slug
  || '');

const tabFromRoute = (): PresentationFormat => {
  const name = String(route?.name ?? '');
  if (name === 'presentation-brief') return 'BRIEF';
  if (name === 'presentation-full') return 'FULL';
  return 'WEBSITE';
};

/** v-show (not v-if) keeps every tab mounted so edits survive tab switches. */
const activeTab = ref<PresentationFormat>(tabFromRoute());
watch(() => route?.name, () => {
  activeTab.value = tabFromRoute();
});

const selectTab = (format: PresentationFormat) => {
  activeTab.value = format;
  void router?.push?.({
    name: TAB_ROUTE_NAMES[format],
    params: { slug: String(route?.params?.slug ?? slug.value) },
  }).catch?.(() => { /* stay on the page if navigation is unavailable */ });
};

const {
  formats,
  items,
  isLoading,
  isSaving,
  error,
  isDirty,
  load,
  save,
  reset,
  setSections,
  setItems,
} = usePresentationConfig();

const showPreview = ref(false);
const showSuccessModal = ref(false);
const showErrorModal = ref(false);
const saveErrorMessage = ref('');
const openPreview = () => { showPreview.value = true; };

const onSectionsUpdate = (sections: PresentationSection[]) => setSections(activeTab.value, sections);
const onItemsUpdate = (nextItems: PresentationItemVisibility[]) => setItems(nextItems);

const handleSave = async () => {
  const saved = await save();
  if (saved) {
    showSuccessModal.value = true;
  } else {
    saveErrorMessage.value = error.value?.message || 'Could not save your presentation settings.';
    showErrorModal.value = true;
  }
};

onMounted(() => { void load(); });
</script>
