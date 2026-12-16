#import <UIKit/UIKit.h>
#import "FluvetroReactNative-Swift.h"

#if RCT_NEW_ARCH_ENABLED
#import <React/RCTViewComponentView.h>
#import <react/renderer/components/FluvetroSpec/ComponentDescriptors.h>
#import <react/renderer/components/FluvetroSpec/EventEmitters.h>
#import <react/renderer/components/FluvetroSpec/Props.h>
#import <react/renderer/components/FluvetroSpec/RCTComponentViewHelpers.h>

using namespace facebook::react;

@interface FLVControlView : RCTViewComponentView <RCTFluvetroControlViewProtocol>
@end

@implementation FLVControlView

+ (ComponentDescriptorProvider)componentDescriptorProvider
{
    return concreteComponentDescriptorProvider<FluvetroControlComponentDescriptor>();
}

- (instancetype)initWithFrame:(CGRect)frame
{
    if ((self = [super initWithFrame:frame])) {
        _props = std::make_shared<const FluvetroControlProps>();
        [self installControl];
    }
    return self;
}

- (void)installControl
{
    FLVGlassControl *control = [[FLVGlassControl alloc] initWithFrame:CGRectZero];
    __weak FLVControlView *owner = self;
    control.onEvent = ^(NSString *kind, NSInteger index, NSString *status, NSString *message, NSInteger height) {
        FLVControlView *view = owner;
        if (!view || !view->_eventEmitter) return;
        auto emitter = std::static_pointer_cast<const FluvetroControlEventEmitter>(view->_eventEmitter);
        FluvetroControlEventEmitter::OnGlassEvent payload;
        payload.kind = kind.UTF8String;
        payload.index = (int)index;
        payload.status = status.UTF8String;
        payload.message = message.UTF8String;
        payload.height = (int)height;
        emitter->onGlassEvent(payload);
    };
    self.contentView = control;
}

- (void)finalizeUpdates:(RNComponentViewUpdateMask)mask
{
    [super finalizeUpdates:mask];
    if (mask & RNComponentViewUpdateMaskProps) {
        const auto &props = *std::static_pointer_cast<const FluvetroControlProps>(_props);
        NSString *json = [[NSString alloc] initWithBytes:props.configuration.data()
            length:props.configuration.size() encoding:NSUTF8StringEncoding];
        [(FLVGlassControl *)self.contentView configure:json];
    }
}

- (void)prepareForRecycle
{
    [(FLVGlassControl *)self.contentView close];
    [super prepareForRecycle];
    [self installControl];
}
@end

#else
#import <React/RCTViewManager.h>
#import <React/RCTComponent.h>

@interface FLVPaperControl : UIView
@property(nonatomic, copy) RCTDirectEventBlock onGlassEvent;
@property(nonatomic, copy) NSString *configuration;
@end

@implementation FLVPaperControl {
    FLVGlassControl *_control;
}

- (instancetype)initWithFrame:(CGRect)frame
{
    if ((self = [super initWithFrame:frame])) {
        _control = [[FLVGlassControl alloc] initWithFrame:self.bounds];
        _control.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
        [self addSubview:_control];
        __weak FLVPaperControl *owner = self;
        _control.onEvent = ^(NSString *kind, NSInteger index, NSString *status, NSString *message, NSInteger height) {
            RCTDirectEventBlock send = owner.onGlassEvent;
            if (send) send(@{@"kind": kind, @"index": @(index), @"status": status, @"message": message, @"height": @(height)});
        };
    }
    return self;
}

- (void)didSetProps:(NSArray<NSString *> *)changedProps
{
    if ([changedProps containsObject:@"configuration"]) [_control configure:self.configuration ?: @""];
}
@end

@interface FLVControlManager : RCTViewManager
@end

@implementation FLVControlManager
RCT_EXPORT_MODULE(FluvetroControl)
RCT_EXPORT_VIEW_PROPERTY(configuration, NSString)
RCT_EXPORT_VIEW_PROPERTY(onGlassEvent, RCTDirectEventBlock)
- (UIView *)view { return [[FLVPaperControl alloc] initWithFrame:CGRectZero]; }
@end
#endif
