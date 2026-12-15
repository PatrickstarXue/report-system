<template>
  <el-date-picker
    v-model="inner"
    type="daterange"
    value-format="YYYYMMDD"
    v-bind="$attrs"
    @change="val => emit('change', val)"
  />
</template>

<script setup>
import { computed } from 'vue'

// 期段选择器：统一 value-format=YYYYMMDD，与 periodRangeParams 直接对接。
// size / unlink-panels / format / placeholder / style 由使用方透传。
const props = defineProps({
  modelValue: { type: Array, default: () => [] }
})
const emit = defineEmits(['update:modelValue', 'change'])

const inner = computed({
  get: () => props.modelValue,
  set: v => emit('update:modelValue', v)
})
</script>
