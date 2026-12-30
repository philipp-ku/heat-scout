/** The topics of the result of an address, in the order of their tabs. */
export const RESULT_TOPICS = ['heat', 'photovoltaics'] as const

export type ResultTopic = (typeof RESULT_TOPICS)[number]
