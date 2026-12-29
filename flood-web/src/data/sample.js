import result from '../../../results/event4_validation.csv?raw'
import weather from '../../../flood-engine/src/test/resources/events/event4.csv?raw'

// 读取一期固定格式的数值样本，按观测时刻匹配雨量和流量。
function rows(csv) {
  return csv.trim().split(/\r?\n/).slice(1).map(line => line.split(','))
}

const rain = new Map(rows(weather).map(([time, ...values]) => [time, values.map(Number)]))
export const points = rows(result).map(([time, observed, simulated, error]) => {
  const values = rain.get(time)
  return {
    time, observed: +observed, simulated: +simulated, error: +error,
    rainfall: values[6], stations: values.slice(0, 6),
  }
})

export const stations = weather.split(/\r?\n/)[0].split(',').slice(1, 7)
  .map(label => label.replace('P_', '').replace('(mm)', ''))

export const peak = points.reduce((a, b) => a.simulated >= b.simulated ? a : b)
export const totalRain = points.reduce((sum, p) => sum + p.rainfall, 0)
const mean = points.reduce((sum, p) => sum + p.observed, 0) / points.length
const sse = points.reduce((sum, p) => sum + p.error ** 2, 0)
export const dc = 1 - sse / points.reduce((sum, p) => sum + (p.observed - mean) ** 2, 0)

export function downloadSample(isRainfall = false) {
  const blob = new Blob(['\uFEFF', isRainfall ? weather.trim() : result.trim()], { type: 'text/csv;charset=utf-8' })
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = isRainfall ? '青河流域-第四场雨情.csv' : '青河流域-第四场洪水检验.csv'
  link.click()
  setTimeout(() => URL.revokeObjectURL(link.href), 1000)
}
