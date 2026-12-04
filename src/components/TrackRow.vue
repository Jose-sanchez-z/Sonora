<script setup lang="ts">
import { AudioLines, Heart, Ellipsis } from "lucide-vue-next";
import { clock } from "../domain/library";
import { current } from "../services/player";
defineProps<{ t: any; i: number }>();
const emit = defineEmits(["play", "favorite", "options"]);
</script>
<template>
  <div class="tr track">
    <button
      class="num"
      :class="{ violet: t.id === current?.id }"
      @click="emit('play')"
    >
      <AudioLines v-if="t.id === current?.id" /><span v-else>{{
        String(i + 1).padStart(2, "0")
      }}</span></button
    ><button class="song" @click="emit('play')">
      <i
        class="cover"
        :style="{ backgroundImage: t.cover ? 'url(' + t.cover + ')' : '' }"
        >{{ t.cover ? "" : t.title[0] }}</i
      >
      <div>
        <strong>{{ t.title }} <em v-if="t.lyric">LETRAS</em></strong
        ><label
          >{{ t.artist }}<span class="mobile"> · {{ t.album }}</span></label
        >
      </div></button
    ><span class="albumcol">{{ t.album }}</span
    ><span class="time">{{ clock(t.duration) }}</span>
    <div class="rowtools">
      <button
        :class="{ pink: t.favorite }"
        aria-label="Favorito"
        @click="emit('favorite')"
      >
        <Heart :fill="t.favorite ? 'currentColor' : 'none'" /></button
      ><button aria-label="Opciones de canción" @click="emit('options')">
        <Ellipsis />
      </button>
    </div>
  </div>
</template>
