const MONTHS = ['jan.', 'fev.', 'mar.', 'abr.', 'mai.', 'jun.', 'jul.', 'ago.', 'set.', 'out.', 'nov.', 'dez.'];

/** A calendar date as YYYY-MM-DD in the local time zone. */
export function localDate(date: Date): string {
  const pad = (value: number, length: number) => String(value).padStart(length, '0');
  return `${pad(date.getFullYear(), 4)}-${pad(date.getMonth() + 1, 2)}-${pad(date.getDate(), 2)}`;
}

/** Due dates are plain calendar dates: they are never turned into instants. */
function parts(value: string): [number, number, number] {
  const [year = 0, month = 1, day = 1] = value.split('-').map(Number);
  return [year, month, day];
}

function shift(value: string, days: number): string {
  const [year, month, day] = parts(value);
  const date = new Date(2000, 0, 1, 12);
  // setFullYear, unlike the constructor, does not read years below 100 as 19xx.
  date.setFullYear(year, month - 1, day + days);
  return localDate(date);
}

export function formatDueDate(value: string, today: string): string {
  if (value === today) return 'Hoje';
  if (value === shift(today, 1)) return 'Amanhã';
  if (value === shift(today, -1)) return 'Ontem';
  const [year, month, day] = parts(value);
  const text = `${day} de ${MONTHS[month - 1] ?? ''}`;
  return year === parts(today)[0] ? text : `${text} de ${year}`;
}

export function isOverdue(dueDate: string, today: string): boolean {
  // Years are at most four digits, padded, so text order is date order.
  return dueDate < today;
}

const instantFormat = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' });

export function formatInstant(value: string): string {
  return instantFormat.format(new Date(value));
}
