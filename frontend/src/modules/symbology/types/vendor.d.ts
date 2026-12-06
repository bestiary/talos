declare module 'milstd' {
  export interface MilStdMainIcon {
    code: string
    entity: string
    'entity type'?: string
    'entity subtype'?: string
    remarks?: string
    geometry?: string
  }

  export interface MilStdModifier {
    code: string
    modifier: string
    category?: string
    remarks?: string
  }

  export interface MilStdSymbolSet {
    name: string
    symbolset?: string
    'main icon': MilStdMainIcon[]
    'modifier 1'?: MilStdModifier[]
    'modifier 2'?: MilStdModifier[]
  }

  export type MilStdCatalog = Record<string, MilStdSymbolSet>

  export const app6d: MilStdCatalog
  export const ms2525d: MilStdCatalog
}

declare module 'milsymbol' {
  export interface MilSymbolOptions {
    size?: number
    simpleStatusModifier?: boolean
    frame?: boolean
    fill?: boolean
    fillOpacity?: number
    icon?: boolean
    outlineWidth?: number
    outlineColor?: string
    strokeWidth?: number
    monoColor?: string
    colorMode?: string | Record<string, string>
    quantity?: string
    reinforcedReduced?: string
    staffComments?: string
    additionalInformation?: string
    evaluationRating?: string
    combatEffectiveness?: string
    signatureEquipment?: string
    higherFormation?: string
    hostile?: string
    iffSif?: string
    direction?: string
    uniqueDesignation?: string
    type?: string
    dtg?: string
    altitudeDepth?: string
    location?: string
    speed?: string
    specialHeadquarters?: string
    platformType?: string
    equipmentTeardownTime?: string
    commonIdentifier?: string
    headquartersElement?: string
  }

  export interface MilSymbolSize {
    width: number
    height: number
  }

  export class Symbol {
    constructor(sidc: string, ...options: Array<MilSymbolOptions | Record<string, string>>)
    asSVG(): string
    asCanvas(ratio?: number): HTMLCanvasElement
    getSize(): MilSymbolSize
    toDataURL(): string
    isValid(): boolean
    setOptions(options: MilSymbolOptions): this
  }

  interface MilSymbolDefaultExport {
    Symbol: typeof Symbol
    getColorMode(mode: string): Record<string, string>
  }

  const ms: MilSymbolDefaultExport
  export default ms
}
