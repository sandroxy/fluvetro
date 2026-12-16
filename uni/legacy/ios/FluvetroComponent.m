#import "DCUniComponent.h"
#import <Fluvetro/Fluvetro-Swift.h>

@interface FLVUniControlComponent : DCUniComponent
@end

@implementation FLVUniControlComponent {
    __weak FLVGlassControl *_control;
}

- (UIView *)loadView
{
    FLVGlassControl *control = [[FLVGlassControl alloc] initWithFrame:CGRectZero];
    _control = control;
    __weak FLVUniControlComponent *owner = self;
    control.onEvent = ^(NSString *kind, NSInteger index, NSString *status, NSString *message, NSInteger height) {
        [owner fireEvent:@"glassevent" params:@{@"detail":@{
            @"kind": kind, @"index": @(index), @"status": status, @"message": message, @"height": @(height)
        }}];
    };
    return control;
}

- (void)viewDidLoad
{
    [super viewDidLoad];
    [self applyConfiguration:self.attributes[@"configuration"]];
}

- (void)updateAttributes:(NSDictionary *)attributes
{
    [super updateAttributes:attributes];
    if (attributes[@"configuration"]) [self applyConfiguration:attributes[@"configuration"]];
}

- (void)applyConfiguration:(id)value
{
    if (!value || value == NSNull.null) [_control clear];
    else if ([value isKindOfClass:NSString.class]) [_control configure:value];
    else [self fireEvent:@"glassevent" params:@{@"detail":@{
        @"kind": @"error", @"index": @(_control.selectedIndex), @"status": @"INVALID_CONFIGURATION",
        @"message": @"Expected a JSON string", @"height": @0
    }}];
}

- (void)viewWillUnload
{
    [_control close];
    _control = nil;
    [super viewWillUnload];
}
@end
