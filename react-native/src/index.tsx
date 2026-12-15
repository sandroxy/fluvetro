import React from 'react';
import {Platform, View, type StyleProp, type ViewProps, type ViewStyle} from 'react-native';
import Control, {type Payload} from './FluvetroControlNativeComponent';
import Marker from './FluvetroSourceNativeComponent';

export type GlassLabel = string | {text: string; enabled?: boolean; icon?: string};
export type GlassOptions = {
  source: string;
  baseColor: string;
  fallbackColor: string;
  dark: boolean;
  color: string;
  selectedColor: string;
  radius?: number;
  textSize?: number;
  active?: boolean;
  /** Permit capture of trusted, unprotected native TextureViews in this source. */
  allowTextures?: boolean;
  priority?: 'low' | 'normal' | 'high';
  enabled?: boolean;
} & (
  | {items: readonly GlassLabel[]; selected: number; allowVerticalScroll?: boolean; label?: never; clickable?: never}
  | {items?: never; selected?: never; allowVerticalScroll?: never; label: GlassLabel; clickable?: boolean}
  | {items?: never; selected?: never; allowVerticalScroll?: never; label?: never; clickable?: false}
);

export type GlassEvent = Payload & {kind: 'press' | 'change' | 'layout' | 'status' | 'error'};

function checkPlatform() {
  if (Platform.OS !== 'android') throw new Error('Fluvetro requires Android.');
}

/** Name one native background subtree. Place the glass outside this subtree. */
export function GlassBackdrop({name, revision, children, ...props}: ViewProps & {name: string; revision?: number}) {
  checkPlatform();
  if (!/^[a-zA-Z0-9_.-]{1,128}$/.test(name)) throw new Error('Invalid backdrop name.');
  return (
    <View {...props} collapsable={false}>
      {children}
      <Marker sourceName={name} revision={revision} pointerEvents="none"
        style={{position: 'absolute', left: 0, top: 0, width: 1, height: 1}} />
    </View>
  );
}

/** Native input commits immediately. Reflect change.index in the next options snapshot. */
export function GlassView({options, style, testID, onGlassEvent}: {
  options: GlassOptions;
  style: StyleProp<ViewStyle>;
  testID?: string;
  onGlassEvent: (event: GlassEvent) => void;
}) {
  checkPlatform();
  return (
    <Control configuration={JSON.stringify(options)} style={style} testID={testID}
      onGlassEvent={event => onGlassEvent(event.nativeEvent as GlassEvent)} />
  );
}
