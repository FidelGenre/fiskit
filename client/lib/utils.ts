import { clsx, type ClassValue } from "clsx";
import { twMerge } from "tailwind-merge";

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs));
}

/*
 * Fechas con formato propio y zona fija. Intl.DateTimeFormat con textos (meses abreviados, "p. m.")
 * puede devolver cadenas distintas en Node y en el navegador, y eso rompe la hidratación de React.
 * Las partes numéricas son estables, así que se arma el texto a mano.
 */
const MESES = ["ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"];
const PARTES = new Intl.DateTimeFormat("en-US", {
  timeZone: "America/Argentina/Buenos_Aires",
  year: "numeric",
  month: "numeric",
  day: "numeric",
  hour: "numeric",
  minute: "numeric",
  second: "numeric",
  hourCycle: "h23",
});

function partes(iso: string) {
  const valores = Object.fromEntries(PARTES.formatToParts(new Date(iso)).map((p) => [p.type, p.value]));
  const dos = (v: string) => v.padStart(2, "0");
  return {
    dia: dos(valores.day),
    mes: MESES[Number(valores.month) - 1],
    anio: valores.year,
    hora: `${dos(valores.hour)}:${dos(valores.minute)}:${dos(valores.second)}`,
  };
}

export function formatearFecha(iso: string | null | undefined) {
  if (!iso) return "—";
  const { dia, mes, anio } = partes(iso);
  return `${dia} ${mes} ${anio}`;
}

export function formatearFechaHora(iso: string | null | undefined) {
  if (!iso) return "—";
  const { dia, mes, hora } = partes(iso);
  return `${dia} ${mes}, ${hora}`;
}

/** 1.284 / 12,9 k: compacto para cifras grandes, exacto para chicas. Sin Intl, por la misma razón que las fechas. */
export function formatearNumero(valor: number) {
  const absoluto = Math.abs(valor);
  if (absoluto >= 1_000_000) return `${(valor / 1_000_000).toFixed(1).replace(".", ",")} M`;
  if (absoluto >= 10_000) return `${(valor / 1_000).toFixed(1).replace(".", ",")} k`;
  return valor.toString().replace(/\B(?=(\d{3})+(?!\d))/g, ".");
}

export function formatearCuit(cuit: string) {
  return cuit.length === 11 ? `${cuit.slice(0, 2)}-${cuit.slice(2, 10)}-${cuit.slice(10)}` : cuit;
}

/** Misma regla que el backend: módulo 11 con pesos 5,4,3,2,7,6,5,4,3,2. */
export function cuitValido(cuit: string) {
  const digitos = cuit.replace(/\D/g, "");
  if (digitos.length !== 11) return false;
  const pesos = [5, 4, 3, 2, 7, 6, 5, 4, 3, 2];
  const suma = pesos.reduce((total, peso, i) => total + peso * Number(digitos[i]), 0);
  let verificador = 11 - (suma % 11);
  if (verificador === 11) verificador = 0;
  return verificador !== 10 && verificador === Number(digitos[10]);
}

/** Hasta dos iniciales para un avatar: "Empresa Demo S.A." → "ED". / Up to two initials for an avatar. */
export function iniciales(nombre: string) {
  const letras = nombre
    .split(/\s+/)
    .filter((palabra) => /^\p{L}/u.test(palabra))
    .slice(0, 2)
    .map((palabra) => palabra[0].toUpperCase())
    .join("");
  return letras || "?";
}
