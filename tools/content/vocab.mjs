/**
 * The recipe vocabulary (content/schema/vocab.json): courses with their old categoryId, meal times,
 * tags, step actions, tools, heat, oven modes, scaling rules, yield modes and ingredient sections.
 * The app keeps the same sets in pl.spizarnia.app.domain.RecipeVocab (a JVM test compares them).
 */
import { readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

export const VOCAB_FILE = join(resolve(dirname(fileURLToPath(import.meta.url)), '..', '..'), 'content', 'schema', 'vocab.json');

let cached = null;
export function loadVocab() {
  if (!cached) cached = JSON.parse(readFileSync(VOCAB_FILE, 'utf8').replace(/^﻿/, ''));
  return cached;
}
