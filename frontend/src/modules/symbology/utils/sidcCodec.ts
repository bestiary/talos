import type { AmplifierKey, AmplifierSpec, CodeOption, SidcParts } from '../types/symbology'

export const DEFAULT_SIDC = '10031000141211020000'

const ALL_TACTICAL_SETS = [
  '01',
  '02',
  '05',
  '06',
  '10',
  '11',
  '15',
  '20',
  '25',
  '27',
  '30',
  '35',
  '36',
  '40',
] as const

export const KNOWN_SYMBOL_SET_CODES = [
  '01',
  '02',
  '05',
  '06',
  '10',
  '11',
  '15',
  '20',
  '25',
  '27',
  '30',
  '35',
  '36',
  '40',
] as const

export const CONTEXT_OPTIONS: readonly CodeOption[] = [
  { code: '0', labelUk: 'Реальність', labelEn: 'Reality' },
  { code: '1', labelUk: 'Навчання', labelEn: 'Exercise' },
  { code: '2', labelUk: 'Симуляція', labelEn: 'Simulation' },
]

export const STANDARD_IDENTITY_OPTIONS: readonly CodeOption[] = [
  { code: '0', labelUk: 'Очікується', labelEn: 'Pending' },
  { code: '1', labelUk: 'Невідомий', labelEn: 'Unknown' },
  { code: '2', labelUk: 'Імовірно свій', labelEn: 'Assumed Friend' },
  { code: '3', labelUk: 'Свій (Сині)', labelEn: 'Friend' },
  { code: '4', labelUk: 'Нейтральний / Цивільний', labelEn: 'Neutral' },
  { code: '5', labelUk: 'Підозрюваний', labelEn: 'Suspect / Joker' },
  { code: '6', labelUk: 'Противник (Червоні)', labelEn: 'Hostile / Faker' },
]

export const STATUS_OPTIONS: readonly CodeOption[] = [
  { code: '0', labelUk: 'Наявний (діючий)', labelEn: 'Present' },
  { code: '1', labelUk: 'Запланований / Імовірний', labelEn: 'Planned / Anticipated' },
  { code: '2', labelUk: 'Боєздатний повністю', labelEn: 'Present / Fully Capable' },
  { code: '3', labelUk: 'Пошкоджений', labelEn: 'Present / Damaged' },
  { code: '4', labelUk: 'Знищений', labelEn: 'Present / Destroyed' },
  { code: '5', labelUk: 'Заповнений повністю', labelEn: 'Present / Full to Capacity' },
]

export const HQTFD_OPTIONS: readonly CodeOption[] = [
  { code: '0', labelUk: 'Не застосовується', labelEn: 'Not Applicable' },
  { code: '1', labelUk: 'Хибний / Макет', labelEn: 'Feint / Dummy' },
  { code: '2', labelUk: 'Штаб / КСП', labelEn: 'Headquarters' },
  { code: '3', labelUk: 'Хибний штаб', labelEn: 'Feint / Dummy HQ' },
  { code: '4', labelUk: 'Тактична група (ТГр)', labelEn: 'Task Force' },
  { code: '5', labelUk: 'Хибна тактична група', labelEn: 'Feint / Dummy Task Force' },
  { code: '6', labelUk: 'Штаб тактичної групи', labelEn: 'Task Force HQ' },
  { code: '7', labelUk: 'Хибний штаб ТГр', labelEn: 'Feint / Dummy Task Force HQ' },
]

export const ECHELON_OPTIONS: readonly CodeOption[] = [
  { code: '00', labelUk: 'Не вказано', labelEn: 'Unspecified' },
  { code: '11', labelUk: 'Екіпаж / Обслуга / Наряд', labelEn: 'Team / Crew' },
  { code: '12', labelUk: 'Відділення', labelEn: 'Squad' },
  { code: '13', labelUk: 'Секція / Група', labelEn: 'Section' },
  { code: '14', labelUk: 'Взвод / Застава', labelEn: 'Platoon / Detachment' },
  { code: '15', labelUk: 'Рота / Батарея / ВПС', labelEn: 'Company / Battery / Troop' },
  { code: '16', labelUk: 'Батальйон / Дивізіон / Комендатура', labelEn: 'Battalion / Squadron' },
  { code: '17', labelUk: 'Полк / Загін', labelEn: 'Regiment / Group' },
  { code: '18', labelUk: 'Бригада', labelEn: 'Brigade' },
  { code: '21', labelUk: 'Дивізія', labelEn: 'Division' },
  { code: '22', labelUk: 'Корпус', labelEn: 'Corps / MEF' },
  { code: '23', labelUk: 'Армія', labelEn: 'Army' },
  { code: '24', labelUk: 'Група армій / Фронт', labelEn: 'Army Group / Front' },
  { code: '25', labelUk: 'Регіон / ТВД', labelEn: 'Region / Theater' },
  { code: '26', labelUk: 'Командування', labelEn: 'Command' },
]

export const MOBILITY_OPTIONS: readonly CodeOption[] = [
  { code: '00', labelUk: 'Не вказано', labelEn: 'Unspecified' },
  { code: '31', labelUk: 'Колісна (обмежена прохідність)', labelEn: 'Wheeled (limited cross-country)' },
  { code: '32', labelUk: 'Колісна підвищеної прохідності', labelEn: 'Wheeled (cross-country)' },
  { code: '33', labelUk: 'Гусенична', labelEn: 'Tracked' },
  { code: '34', labelUk: 'Колісно-гусенична', labelEn: 'Wheeled and tracked' },
  { code: '35', labelUk: 'Буксирувана', labelEn: 'Towed' },
  { code: '36', labelUk: 'Залізнична', labelEn: 'Rail' },
  { code: '37', labelUk: 'Вʼючна', labelEn: 'Pack animals' },
  { code: '41', labelUk: 'Над снігом (тягач)', labelEn: 'Over snow (prime mover)' },
  { code: '42', labelUk: 'Сани', labelEn: 'Sled' },
  { code: '51', labelUk: 'Баржа', labelEn: 'Barge' },
  { code: '52', labelUk: 'Амфібійна (плаваюча)', labelEn: 'Amphibious' },
]

export const LEADERSHIP_OPTIONS: readonly CodeOption[] = [
  { code: '00', labelUk: 'Не вказано', labelEn: 'Unspecified' },
  { code: '71', labelUk: 'Командир / Лідер', labelEn: 'Leader' },
]

export const TOWED_ARRAY_OPTIONS: readonly CodeOption[] = [
  { code: '00', labelUk: 'Не вказано', labelEn: 'Unspecified' },
  { code: '61', labelUk: 'Коротка буксирувана ГАС', labelEn: 'Short towed array' },
  { code: '62', labelUk: 'Довга буксирувана ГАС', labelEn: 'Long towed array' },
]

export const UNSPECIFIED_AMPLIFIER_OPTIONS: readonly CodeOption[] = [
  { code: '00', labelUk: 'Не застосовується', labelEn: 'Not Applicable' },
]

export const SYMBOL_CATEGORY_OPTIONS: readonly CodeOption[] = [
  { code: 'TACTICAL_BLUE', labelUk: 'Тактичні (Свої)', labelEn: 'Tactical (Blue)' },
  { code: 'TACTICAL_RED', labelUk: 'Тактичні (Противник)', labelEn: 'Tactical (Red)' },
  { code: 'UAV', labelUk: 'БПЛА / FPV', labelEn: 'UAV / FPV' },
  { code: 'BORDER', labelUk: 'Прикордонні дії', labelEn: 'Border Operations' },
  { code: 'INSTALLATIONS', labelUk: 'Споруди та обʼєкти', labelEn: 'Installations' },
  { code: 'CIVILIAN', labelUk: 'Цивільні', labelEn: 'Civilian' },
  { code: 'CUSTOM', labelUk: 'Користувацькі', labelEn: 'Custom' },
]

export const AMPLIFIER_SPECS: readonly AmplifierSpec[] = [
  {
    key: 'uniqueDesignation',
    fieldCode: 'T',
    labelUk: 'Унікальне позначення / Позивний',
    labelEn: 'Unique Designation',
    placeholderUk: 'Напр. 1 МБ, КСП-1, ВПС-3',
    placeholderEn: 'e.g. 1 BN, OP-1',
    symbolSets: ALL_TACTICAL_SETS,
  },
  {
    key: 'higherFormation',
    fieldCode: 'M',
    labelUk: 'Старший підрозділ',
    labelEn: 'Higher Formation',
    placeholderUk: 'Напр. 72 ОМБр',
    placeholderEn: 'e.g. 72 BDE',
    symbolSets: ['10', '11', '15', '20', '27', '30', '35'],
  },
  {
    key: 'combatEffectiveness',
    fieldCode: 'K',
    labelUk: 'Боєздатність',
    labelEn: 'Combat Effectiveness',
    placeholderUk: 'Напр. 100%, FO',
    placeholderEn: 'e.g. 100%, FO',
    symbolSets: ['10', '11', '20', '27', '30', '35'],
  },
  {
    key: 'reinforcedReduced',
    fieldCode: 'F',
    labelUk: 'Посилений / Ослаблений',
    labelEn: 'Reinforced / Reduced',
    placeholderUk: '+ / - / (±)',
    placeholderEn: '+ / - / (±)',
    symbolSets: ['10', '11', '27'],
  },
  {
    key: 'type',
    fieldCode: 'V',
    labelUk: 'Тип озброєння / техніки',
    labelEn: 'Equipment Type',
    placeholderUk: 'Напр. БМП-2, 155мм, Т-64',
    placeholderEn: 'e.g. BMP-2, 155mm',
    symbolSets: ['01', '02', '05', '06', '10', '15', '20', '27', '30', '35', '36'],
  },
  {
    key: 'quantity',
    fieldCode: 'C',
    labelUk: 'Кількість',
    labelEn: 'Quantity',
    placeholderUk: 'Напр. 3, 12',
    placeholderEn: 'e.g. 3, 12',
    symbolSets: ['01', '02', '05', '10', '15', '20', '25', '27', '30', '35', '40'],
  },
  {
    key: 'staffComments',
    fieldCode: 'G',
    labelUk: 'Коментарі штабу',
    labelEn: 'Staff Comments',
    placeholderUk: 'Примітка штабу',
    placeholderEn: 'Staff note',
    symbolSets: ALL_TACTICAL_SETS,
  },
  {
    key: 'additionalInformation',
    fieldCode: 'H',
    labelUk: 'Додаткова інформація',
    labelEn: 'Additional Information',
    placeholderUk: 'Додаткові деталі',
    placeholderEn: 'Additional details',
    symbolSets: ALL_TACTICAL_SETS,
  },
  {
    key: 'speed',
    fieldCode: 'Z',
    labelUk: 'Швидкість',
    labelEn: 'Speed',
    placeholderUk: 'Напр. 45 км/г',
    placeholderEn: 'e.g. 45 km/h',
    symbolSets: ['01', '02', '05', '06', '10', '15', '27', '30', '35'],
  },
  {
    key: 'altitudeDepth',
    fieldCode: 'X',
    labelUk: 'Висота / Глибина',
    labelEn: 'Altitude / Depth',
    placeholderUk: 'Напр. 350м, FL120',
    placeholderEn: 'e.g. 350m, FL120',
    symbolSets: ['01', '02', '05', '06', '10', '15', '20', '25', '30', '35', '36'],
  },
  {
    key: 'direction',
    fieldCode: 'Q',
    labelUk: 'Напрямок руху (азимут°)',
    labelEn: 'Direction of Movement (°)',
    placeholderUk: '0..359',
    placeholderEn: '0..359',
    symbolSets: ['01', '02', '05', '06', '10', '15', '27', '30', '35', '40'],
  },
  {
    key: 'dtg',
    fieldCode: 'W',
    labelUk: 'Дата-час (DTG)',
    labelEn: 'Date-Time Group (DTG)',
    placeholderUk: 'Напр. 120830Z',
    placeholderEn: 'e.g. 120830Z',
    symbolSets: ALL_TACTICAL_SETS,
  },
  {
    key: 'location',
    fieldCode: 'Y',
    labelUk: 'Координати (MGRS / WGS84)',
    labelEn: 'Location',
    placeholderUk: 'Напр. 36U UA 123 456',
    placeholderEn: 'e.g. 36U UA 123 456',
    symbolSets: ALL_TACTICAL_SETS,
  },
  {
    key: 'evaluationRating',
    fieldCode: 'J',
    labelUk: 'Оцінка достовірності',
    labelEn: 'Evaluation Rating',
    placeholderUk: 'Напр. A1, B2',
    placeholderEn: 'e.g. A1, B2',
    symbolSets: ['01', '02', '10', '11', '15', '20', '27', '30', '35', '40'],
  },
  {
    key: 'hostile',
    fieldCode: 'N',
    labelUk: 'Позначка ворога (ENY)',
    labelEn: 'Hostile Indicator',
    placeholderUk: 'ENY',
    placeholderEn: 'ENY',
    symbolSets: ['10', '15', '20', '25', '27', '30', '35', '40'],
  },
  {
    key: 'iffSif',
    fieldCode: 'P',
    labelUk: 'Свій-чужий (IFF/SIF)',
    labelEn: 'IFF / SIF',
    placeholderUk: 'Код IFF',
    placeholderEn: 'IFF code',
    symbolSets: ['01', '02', '10', '15', '20', '30', '35'],
  },
  {
    key: 'signatureEquipment',
    fieldCode: 'L',
    labelUk: 'Електронна сигнатура',
    labelEn: 'Signature Equipment',
    placeholderUk: '!',
    placeholderEn: '!',
    symbolSets: ['10', '15', '30', '35'],
  },
  {
    key: 'specialHeadquarters',
    fieldCode: 'AA',
    labelUk: 'Спеціальне командування',
    labelEn: 'Special C2 Headquarters',
    placeholderUk: 'Напр. ОУВ, ОТУ',
    placeholderEn: 'e.g. JTF, HQ',
    symbolSets: ['10', '11'],
  },
  {
    key: 'platformType',
    fieldCode: 'AD',
    labelUk: 'Тип платформи (ELNOT)',
    labelEn: 'Platform Type',
    placeholderUk: 'ELNOT / Тип',
    placeholderEn: 'ELNOT / Type',
    symbolSets: ['01', '15', '30', '35'],
  },
  {
    key: 'equipmentTeardownTime',
    fieldCode: 'AE',
    labelUk: 'Час згортання (хв)',
    labelEn: 'Equipment Teardown Time',
    placeholderUk: 'Напр. 5m',
    placeholderEn: 'e.g. 5m',
    symbolSets: ['10', '15', '20'],
  },
  {
    key: 'commonIdentifier',
    fieldCode: 'AF',
    labelUk: 'Загальна назва комплексу',
    labelEn: 'Common Identifier',
    placeholderUk: 'Напр. ЗРК, РЕБ',
    placeholderEn: 'e.g. SAM, EW',
    symbolSets: ['01', '10', '15', '30', '35'],
  },
  {
    key: 'headquartersElement',
    fieldCode: 'AH',
    labelUk: 'Елемент штабу',
    labelEn: 'Headquarters Element',
    placeholderUk: 'MAIN / TAC / REAR',
    placeholderEn: 'MAIN / TAC / REAR',
    symbolSets: ['10', '11', '20'],
  },
]

export interface AmplifierGroupSpec {
  scope: 'ECHELON' | 'MOBILITY' | 'LEADERSHIP' | 'TOWED_ARRAY' | 'NONE'
  labelUk: string
  labelEn: string
  options: readonly CodeOption[]
}

export function getAmplifierGroupForSymbolSet(symbolSet: string): AmplifierGroupSpec {
  switch (symbolSet) {
    case '10':
      return {
        scope: 'ECHELON',
        labelUk: 'Ешелон / Рівень підрозділу',
        labelEn: 'Echelon',
        options: ECHELON_OPTIONS,
      }
    case '15':
      return {
        scope: 'MOBILITY',
        labelUk: 'Мобільність / Шасі',
        labelEn: 'Mobility',
        options: MOBILITY_OPTIONS,
      }
    case '27':
      return {
        scope: 'LEADERSHIP',
        labelUk: 'Ознака керівництва',
        labelEn: 'Leadership',
        options: LEADERSHIP_OPTIONS,
      }
    case '30':
    case '35':
      return {
        scope: 'TOWED_ARRAY',
        labelUk: 'Буксирувана ГАС',
        labelEn: 'Towed Array',
        options: TOWED_ARRAY_OPTIONS,
      }
    default:
      return {
        scope: 'NONE',
        labelUk: 'Підсилювач (Ешелон / Мобільність)',
        labelEn: 'Echelon / Mobility',
        options: UNSPECIFIED_AMPLIFIER_OPTIONS,
      }
  }
}

export function getAmplifiersForSymbolSet(symbolSet: string): readonly AmplifierSpec[] {
  return AMPLIFIER_SPECS.filter((spec) => spec.symbolSets.includes(symbolSet))
}

export function sanitizeSidc20(raw: string | null | undefined): string {
  if (!raw) return DEFAULT_SIDC
  const digits = raw.replace(/\D/g, '')
  if (digits.length === 0) return DEFAULT_SIDC
  if (digits.length === 20) return digits
  if (digits.length > 20) return digits.slice(0, 20)
  return digits.padEnd(20, '0')
}

export function isValidSidc20(raw: string): boolean {
  if (!/^[0-9]{20}$/.test(raw)) return false
  const version = raw.slice(0, 2)
  const context = raw.charAt(2)
  const sid = raw.charAt(3)
  const status = raw.charAt(6)
  const hqtfd = raw.charAt(7)
  if (version !== '10' && version !== '11' && version !== '13') return false
  if (context > '2' || sid > '6' || status > '5' || hqtfd > '7') return false
  return true
}

export function parseSidc20(code: string): SidcParts {
  const s = sanitizeSidc20(code)
  return {
    version: s.slice(0, 2),
    context: s.slice(2, 3),
    standardIdentity: s.slice(3, 4),
    symbolSet: s.slice(4, 6),
    status: s.slice(6, 7),
    hqtfd: s.slice(7, 8),
    amplifier: s.slice(8, 10),
    entity: s.slice(10, 12),
    entityType: s.slice(12, 14),
    entitySubType: s.slice(14, 16),
    modifierOne: s.slice(16, 18),
    modifierTwo: s.slice(18, 20),
  }
}

export function buildSidc20(parts: SidcParts): string {
  const pad = (val: string, len: number): string =>
    val.replace(/\D/g, '').padStart(len, '0').slice(0, len)
  return (
    pad(parts.version || '10', 2) +
    pad(parts.context, 1) +
    pad(parts.standardIdentity, 1) +
    pad(parts.symbolSet, 2) +
    pad(parts.status, 1) +
    pad(parts.hqtfd, 1) +
    pad(parts.amplifier, 2) +
    pad(parts.entity, 2) +
    pad(parts.entityType, 2) +
    pad(parts.entitySubType, 2) +
    pad(parts.modifierOne, 2) +
    pad(parts.modifierTwo, 2)
  )
}

export function getMainIconCode(parts: SidcParts): string {
  return `${parts.entity}${parts.entityType}${parts.entitySubType}`
}

export function applyMainIconCode(parts: SidcParts, iconCode: string): SidcParts {
  const normalized = iconCode.replace(/\D/g, '').padEnd(6, '0').slice(0, 6)
  return {
    ...parts,
    entity: normalized.slice(0, 2),
    entityType: normalized.slice(2, 4),
    entitySubType: normalized.slice(4, 6),
  }
}

export function escapeHtml(input: string): string {
  return input
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

export function sanitizeAmplifierRecord(
  raw: Record<string, string | undefined> | null | undefined,
): Record<string, string> {
  const clean: Record<string, string> = {}
  if (!raw) return clean
  for (const [key, value] of Object.entries(raw)) {
    if (typeof value === 'string' && value.trim().length > 0) {
      clean[key] = value.trim()
    }
  }
  return clean
}

export function isKnownAmplifierKey(key: string): key is AmplifierKey {
  return AMPLIFIER_SPECS.some((spec) => spec.key === key)
}
