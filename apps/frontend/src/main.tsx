import { mountForkApp } from './bootstrap'
import './index.css'

const rootElement = document.getElementById('root')
if (!rootElement) {
  throw new Error('Fork frontend root element is missing')
}

mountForkApp(rootElement)
