import React from 'react';
import { Icon } from '@chakra-ui/react';

const BrandMark = ({ boxSize = 7, ...props }) => (
  <Icon
    viewBox="0 0 64 64"
    boxSize={boxSize}
    fill="none"
    aria-hidden="true"
    data-testid="easysell-brand-mark"
    flexShrink={0}
    {...props}
  >
    <defs>
      <linearGradient id="easysell-brand-bg" x1="8" y1="4" x2="56" y2="60" gradientUnits="userSpaceOnUse">
        <stop offset="0%" stopColor="#2563EB" />
        <stop offset="100%" stopColor="#1E40AF" />
      </linearGradient>
    </defs>
    <rect x="2" y="2" width="60" height="60" rx="14" fill="url(#easysell-brand-bg)" />
    <path
      d="M23.5 23V18.5C23.5 13.8056 27.3056 10 32 10C36.6944 10 40.5 13.8056 40.5 18.5V23"
      stroke="#FFFFFF"
      strokeWidth="4.5"
      strokeLinecap="round"
    />
    <rect x="15" y="22" width="34" height="30" rx="7.5" fill="#FFFFFF" />
    <path
      d="M24.2 37L29.5 42.3L40 31.8"
      stroke="#1D4ED8"
      strokeWidth="4.6"
      strokeLinecap="round"
      strokeLinejoin="round"
    />
  </Icon>
);

export default BrandMark;
