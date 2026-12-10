// Deliberately bad: used only by lint-rule.test.ts to prove the "no direct network" rule fires (AC-7.7).
import axios from 'axios';

export async function bad() {
  await fetch('/x');
  await window.fetch('/y');
  await globalThis.fetch('/z');
  return new XMLHttpRequest() && axios;
}
