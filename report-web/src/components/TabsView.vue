<template>
  <div v-if="tabs.length" class="tabs-bar" @contextmenu.prevent>
    <div class="tabs-scroll">
      <div v-for="tab in tabs" :key="tab.key" class="tab"
        :class="{ active: tab.key === activeKey }"
        @click="activate(tab)" @contextmenu.prevent="openMenu($event, tab)">
        <span class="tab-dot" />
        <span class="tab-title">{{ tab.title }}</span>
        <button v-if="tab.closable && tabs.length > 1" class="tab-close" title="关闭窗口"
          @click.stop="closeOne(tab)">
          <el-icon><Close /></el-icon>
        </button>
      </div>
    </div>

    <teleport to="body">
      <div v-if="menu.visible" class="ctx-mask" @click="menu.visible = false" @contextmenu.prevent="menu.visible = false">
        <ul class="ctx-menu" :style="{ left: menu.x + 'px', top: menu.y + 'px' }" @click.stop>
          <li @click="onCloseCurrent">关闭当前</li>
          <li @click="onCloseOthers">关闭其他</li>
          <li @click="onCloseAll">关闭全部</li>
        </ul>
      </div>
    </teleport>
  </div>
</template>

<script setup>
import { computed, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { Close } from '@element-plus/icons-vue'
import { useTabs, closeTab, closeCurrent, closeOthers, closeAll } from '../store/tabs'

const router = useRouter()
const tabsStore = useTabs()
const tabs = computed(() => tabsStore.tabs)
const activeKey = computed(() => tabsStore.activeKey)

const menu = reactive({ visible: false, x: 0, y: 0, key: '' })

function activate(tab) {
  menu.visible = false
  if (tab.key !== activeKey.value) router.push(tab.key)
}

function closeOne(tab) {
  const wasActive = tab.key === activeKey.value
  const target = closeTab(tab.key)
  if (wasActive && target && target !== tab.key) router.push(target)
}

function openMenu(e, tab) {
  menu.key = tab.key
  menu.x = Math.min(e.clientX, window.innerWidth - 140)
  menu.y = Math.min(e.clientY, window.innerHeight - 120)
  menu.visible = true
}

function jump(target) {
  menu.visible = false
  if (target) router.push(target)
}

function onCloseCurrent() {
  if (menu.key !== activeKey.value) router.push(menu.key)
  jump(closeCurrent())
}
function onCloseOthers() { jump(closeOthers(menu.key)) }
function onCloseAll() { jump(closeAll()) }
</script>

<style scoped>
.tabs-bar { position: relative; z-index: 5; flex: none; margin: -16px -16px 10px; padding: 0 10px; height: 38px; display: flex; align-items: center; background: var(--wb-surface); border-bottom: 1px solid var(--wb-line); overflow: hidden; }
:global([data-theme="glass"]) .tabs-bar { background: transparent; box-shadow: none; }
.tabs-scroll { flex: 1; display: flex; align-items: center; gap: 4px; overflow-x: auto; overflow-y: hidden; scrollbar-width: none; }
.tabs-scroll::-webkit-scrollbar { display: none; }
.tab { flex: none; display: inline-flex; align-items: center; gap: 6px; height: 28px; padding: 0 8px 0 10px; border: 1px solid var(--wb-line); border-radius: var(--wb-radius); background: var(--wb-surface-sunken, var(--wb-surface)); color: var(--wb-ink-3); font-size: 12px; line-height: 1; cursor: pointer; user-select: none; transition: color var(--wb-dur) var(--wb-ease), background var(--wb-dur) var(--wb-ease), border-color var(--wb-dur) var(--wb-ease); }
.tab:hover { color: var(--wb-ink); border-color: var(--wb-line-strong); }
.tab.active { color: var(--wb-ink); background: var(--wb-brand-soft); border-color: var(--wb-brand-line); font-weight: 600; }
.tab-dot { flex: none; width: 5px; height: 5px; border-radius: 50%; background: var(--wb-line-strong); }
.tab.active .tab-dot { background: var(--wb-brand); }
.tab-title { max-width: 150px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.tab-close { flex: none; display: inline-flex; align-items: center; justify-content: center; width: 16px; height: 16px; padding: 0; border: none; border-radius: 3px; background: transparent; color: var(--wb-ink-4); cursor: pointer; font-size: 11px; }
.tab-close:hover { background: var(--wb-line); color: var(--wb-ink); }
.ctx-mask { position: fixed; inset: 0; z-index: 3000; }
.ctx-menu { position: fixed; min-width: 118px; margin: 0; padding: 4px; list-style: none; border: 1px solid var(--wb-line); border-radius: var(--wb-radius); background: var(--wb-surface); box-shadow: 0 8px 24px rgba(0, 0, 0, .14); }
.ctx-menu li { padding: 7px 12px; border-radius: var(--wb-radius); color: var(--wb-ink-2); font-size: 12px; cursor: pointer; }
.ctx-menu li:hover { background: var(--wb-brand-soft); color: var(--wb-ink); }
@media (max-width: 700px) { .tab-title { max-width: 100px; } }
</style>
