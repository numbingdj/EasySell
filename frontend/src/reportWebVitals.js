const reportWebVitals = (onPerfEntry) => {
  const callback = typeof onPerfEntry === 'function'
    ? onPerfEntry
    : (metric) => {
      if (typeof window !== 'undefined' && typeof window.gtag === 'function') {
        window.gtag('event', metric.name, {
          value: Math.round(metric.name === 'CLS' ? metric.value * 1000 : metric.value),
          event_category: 'Web Vitals',
          event_label: metric.id,
          non_interaction: true,
        });
      } else if (process.env.NODE_ENV === 'development') {
        console.debug('[WebVitals]', metric.name, Math.round(metric.value * 100) / 100);
      }
    };

  import('web-vitals').then(({ getCLS, getFID, getFCP, getLCP, getTTFB }) => {
    getCLS(callback);
    getFID(callback);
    getFCP(callback);
    getLCP(callback);
    getTTFB(callback);
  }).catch(() => {});
};

export default reportWebVitals;
