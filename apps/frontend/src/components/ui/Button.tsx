import { Link, type LinkProps } from 'react-router-dom'
import type { ButtonHTMLAttributes } from 'react'
import { cn } from '../../lib/cn'

type Variant = 'primary' | 'secondary' | 'ghost'
type Size = 'sm' | 'md'

const variantClass: Record<Variant, string> = {
  primary:
    'bg-primary text-white hover:bg-primary-hover active:bg-primary-hover/95 disabled:bg-primary/40 border border-transparent shadow-none',
  secondary:
    'bg-surface text-text border border-border hover:bg-bg hover:border-border-strong disabled:opacity-50',
  ghost:
    'bg-transparent text-text-secondary border border-transparent hover:bg-stone-100/80 hover:text-text disabled:opacity-50',
}

const sizeClass: Record<Size, string> = {
  sm: 'min-h-8 px-3 text-sm gap-1.5',
  md: 'min-h-10 px-4 text-sm gap-2',
}

const baseClass =
  'inline-flex items-center justify-center rounded-btn font-medium transition-colors duration-150 ' +
  'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary/25 focus-visible:ring-offset-1 ' +
  'disabled:cursor-not-allowed'

type ButtonProps = ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: Variant
  size?: Size
}

export function Button({
  className,
  variant = 'primary',
  size = 'md',
  type = 'button',
  ...props
}: ButtonProps) {
  return (
    <button
      type={type}
      className={cn(baseClass, variantClass[variant], sizeClass[size], className)}
      {...props}
    />
  )
}

type ButtonLinkProps = LinkProps & {
  variant?: Variant
  size?: Size
  className?: string
}

export function ButtonLink({
  className,
  variant = 'primary',
  size = 'md',
  ...props
}: ButtonLinkProps) {
  return (
    <Link
      className={cn(baseClass, variantClass[variant], sizeClass[size], className)}
      {...props}
    />
  )
}
