import type { ButtonHTMLAttributes } from 'react';

type Variant = 'primary' | 'outline' | 'text' | 'danger' | 'text-danger';

const CLASS: Record<Variant, string> = {
  primary: 'btn-primary',       // the one orange action per view
  outline: 'btn-outline',
  text: 'btn-text',             // ledger row actions
  danger: 'btn-danger',
  'text-danger': 'btn-text btn-text--danger',
};

export default function Button({
  variant = 'outline',
  className = '',
  type = 'button',
  ...rest
}: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: Variant }) {
  return <button type={type} className={`${CLASS[variant]} ${className}`} {...rest} />;
}
