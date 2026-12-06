import { extendTheme } from '@chakra-ui/react';
import { mode } from '@chakra-ui/theme-tools';

const styles = {
  global: (props) => ({
    body: {
      bg: mode('#F6F8FA', '#12151B')(props),
      color: mode('#111827', '#F3F4F6')(props),
      transition: 'background-color 0.18s ease, color 0.18s ease',
    },
    '::selection': {
      bg: 'accent.100',
      color: 'brand.900',
    },
  }),
};

const colors = {
  brand: {
    50: '#F8FAFC',
    100: '#F1F5F9',
    200: '#DCE2EA',
    300: '#CBD5E1',
    400: '#94A3B8',
    500: '#4B5563',
    600: '#374151',
    700: '#1F2937',
    800: '#181C24',
    900: '#111827',
  },
  accent: {
    50: '#EFF6FF',
    100: '#DBEAFE',
    200: '#BFDBFE',
    300: '#93C5FD',
    400: '#60A5FA',
    500: '#2563EB',
    600: '#1D4ED8',
    700: '#1E40AF',
    800: '#1E3A8A',
    900: '#172554',
  },
  surface: {
    light: '#FFFFFF',
    dark: '#191C21',
  },
};

const fonts = {
  heading: `'Plus Jakarta Sans', -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif`,
  body: `'Plus Jakarta Sans', -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif`,
};

const shadows = {
  card: '0 1px 2px rgba(17, 24, 39, 0.04)',
  cardHover: '0 6px 18px rgba(17, 24, 39, 0.07)',
  elevated: '0 12px 28px rgba(17, 24, 39, 0.10)',
  soft: '0 1px 2px rgba(17, 24, 39, 0.04)',
};

const components = {
  Button: {
    baseStyle: {
      fontWeight: '600',
      borderRadius: '8px',
      transition: 'background-color 0.16s ease, border-color 0.16s ease, color 0.16s ease, transform 0.12s ease',
    },
    variants: {
      solid: (props) => ({
        bg: mode('accent.600', 'accent.500')(props),
        color: 'white',
        _hover: {
          bg: mode('accent.700', 'accent.600')(props),
          _disabled: {
            bg: mode('accent.600', 'accent.500')(props),
          },
        },
        _active: {
          transform: 'scale(0.99)',
        },
      }),
      outline: (props) => ({
        borderColor: mode('#DCE2EA', '#2A303C')(props),
        color: mode('#111827', '#F3F4F6')(props),
        borderWidth: '1px',
        bg: mode('white', '#191C21')(props),
        _hover: {
          bg: mode('#F1F5F9', '#222731')(props),
          borderColor: mode('#94A3B8', '#4B5563')(props),
        },
      }),
      ghost: (props) => ({
        color: mode('#4B5563', '#D1D5DB')(props),
        _hover: {
          bg: mode('#EEF2F6', '#222731')(props),
          color: mode('#111827', 'white')(props),
        },
      }),
    },
  },
  Card: {
    baseStyle: (props) => ({
      container: {
        bg: mode('#FFFFFF', '#191C21')(props),
        borderColor: mode('#DCE2EA', '#2A303C')(props),
        borderWidth: '1px',
        borderRadius: '12px',
        boxShadow: 'card',
      },
    }),
  },
  Badge: {
    baseStyle: {
      borderRadius: '6px',
      px: 2,
      py: 0.5,
      fontWeight: '600',
      fontSize: 'xs',
    },
  },
  Input: {
    variants: {
      outline: (props) => ({
        field: {
          borderRadius: '8px',
          bg: mode('#FFFFFF', '#14171D')(props),
          borderColor: mode('#DCE2EA', '#2A303C')(props),
          _focus: {
            borderColor: 'accent.600',
            boxShadow: '0 0 0 1px var(--chakra-colors-accent-600)',
          },
          _hover: {
            borderColor: mode('#94A3B8', '#4B5563')(props),
          },
        },
      }),
    },
  },
  Heading: {
    baseStyle: {
      fontWeight: '700',
      letterSpacing: '-0.02em',
    },
  },
};

const config = {
  initialColorMode: 'light',
  useSystemColorMode: false,
};

const theme = extendTheme({ config, styles, colors, fonts, shadows, components });

export default theme;
