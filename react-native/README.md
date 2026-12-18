# Fluvetro for React Native

Native glass surfaces, press feedback and horizontal selection for Android and iOS.
The app owns content, appearance and navigation. See the [integration guide](https://github.com/sandroxy/fluvetro/blob/main/doc/frameworks-EN.md) for the options, events and fallback behavior.

## Installation

Use React Native 0.81 with React 19, autolinking and the React Native Gradle plugin.
The same JS API works with Fabric and Paper. This module needs a native build.

- With the registry release, install `@sandrox/fluvetro@1.0.0` and enable `mavenCentral()` in the Android dependency repositories. With a local build, install the packed tarball and configure its matching [local Maven repository](https://github.com/sandroxy/fluvetro/blob/main/native/android/README-EN.md#local-dependency).
- On Android use API 24 or later. Enhanced rendering requires API 33+, hardware acceleration and an eligible backdrop. The adapter resolves both Android libraries through Gradle.
- On iOS use Xcode 26 or later and target iOS 15.1+. Run `pod install` in the iOS directory. The package contains its own Swift sources. Link Fluvetro only once.
- Rebuild the app after installation, upgrades or architecture changes. Reinstall Pods after switching architectures.

## Example

```tsx
import React, {useState} from 'react';
import {View} from 'react-native';
import {GlassBackdrop, GlassView} from '@sandrox/fluvetro';

export function Filter() {
  const [selected, select] = useState(0);
  return (
    <View style={{height: 140}}>
      <GlassBackdrop name="scene" style={{flex: 1, backgroundColor: '#83A9D3'}} />
      <GlassView
        style={{position: 'absolute', left: 20, right: 20, top: 40, height: 60}}
        options={{
          source: 'scene', dark: false, baseColor: '#FFFFFF', fallbackColor: '#DDDDDD',
          color: '#102040', selectedColor: '#005BCD', items: ['All', 'Warm', 'Cool'], selected,
        }}
        onGlassEvent={event => {
          if (event.kind === 'change') select(event.index);
          if (event.kind === 'error') console.error(event.message);
        }}
      />
    </View>
  );
}
```

On Android put the content to be sampled inside the named backdrop and place the control above it as a sibling.
On iOS UIKit samples the content behind the control. Use `active: false` for a hidden page that remains mounted.
Update the height from layout events when adapting to larger text. Choose `dragReleasePolicy: 'inside'` to cancel a selection released outside the bar. The default is `'preview'`.
