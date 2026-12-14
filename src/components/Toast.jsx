import { LockIcon } from './icons'

export default function Toast({ message, isVisible }) {
  return (
    <div className={'toast ' + (isVisible ? 'show' : '')}>
      <LockIcon />
      <span>{message}</span>
    </div>
  )
}
