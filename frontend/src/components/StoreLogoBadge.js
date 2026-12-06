import React, { useEffect, useState } from 'react';
import { Flex, Image, Skeleton, useColorModeValue } from '@chakra-ui/react';
import BrandMark from './BrandMark';

const StoreLogoBadge = ({
  isStorefront,
  storeLogo,
  storeLabel = 'Store',
  storeConfigLoaded = true,
  boxSize = '28px',
  borderColor,
}) => {
  const [imgFailed, setImgFailed] = useState(false);
  const monogramBg = useColorModeValue('#EFF6FF', 'rgba(37, 99, 235, 0.16)');
  const monogramColor = useColorModeValue('accent.600', 'accent.400');
  const fallbackBorder = useColorModeValue('#DCE2EA', '#2A303C');

  useEffect(() => {
    setImgFailed(false);
  }, [storeLogo]);

  if (!isStorefront) {
    return <BrandMark boxSize={boxSize} />;
  }

  if (!storeConfigLoaded) {
    return <Skeleton boxSize={boxSize} borderRadius="6px" flexShrink={0} />;
  }

  if (storeLogo && !imgFailed) {
    return (
      <Image
        src={storeLogo}
        alt={`${storeLabel} logo`}
        boxSize={boxSize}
        borderRadius="6px"
        objectFit="cover"
        borderWidth="1px"
        borderColor={borderColor || fallbackBorder}
        flexShrink={0}
        onError={() => setImgFailed(true)}
      />
    );
  }

  const initial = String(storeLabel || 'S').trim().charAt(0).toUpperCase() || 'S';

  return (
    <Flex
      w={boxSize}
      h={boxSize}
      borderRadius="6px"
      bg={monogramBg}
      color={monogramColor}
      borderWidth="1px"
      borderColor={borderColor || fallbackBorder}
      align="center"
      justify="center"
      fontWeight="800"
      fontSize={parseInt(boxSize, 10) <= 24 ? 'xs' : 'sm'}
      lineHeight="1"
      flexShrink={0}
      aria-hidden="true"
    >
      {initial}
    </Flex>
  );
};

export default StoreLogoBadge;
