import React, {useState} from 'react';
import {View} from 'react-native';
import {GlassBackdrop, GlassView} from '@sandrox/fluvetro';

export function GlassExample() {
  const [selected, select] = useState(0);
  const [height, resize] = useState(56);
  return (
    <View style={{flex: 1, overflow: 'visible'}}>
      <GlassBackdrop name="scene" style={{flex: 1, backgroundColor: '#83A9D3'}}>
        <View style={{marginLeft: 60, width: 70, height: 450, backgroundColor: '#D05F69'}} />
      </GlassBackdrop>
      <GlassView
        style={{position: 'absolute', left: 28, top: 100, width: 300, height}}
        options={{
          source: 'scene', priority: 'high', dark: false, baseColor: '#FFFFFF', fallbackColor: '#DDDDDD',
          color: '#102040', selectedColor: '#005BCD', items: ['One', 'Two', 'Three'], selected,
        }}
        onGlassEvent={event => {
          if (event.kind === 'change') select(event.index);
          if (event.kind === 'layout') resize(Math.max(56, event.height));
          if (event.kind === 'error') console.error(event.message);
          if (event.kind === 'status') console.log(event.status);
        }}
      />
    </View>
  );
}
