namespace RhYMe.Core.Engine;

// The constants of RhYMe.Core's AtariStHardware the copied filters read.
public static class AtariStHardware
{
    public const int MfpClock = 2_457_600;
    public const int SystemClock = 32_084_988;
    public const int YmMasterClock = SystemClock / 16;
    public const double YmFclk = YmMasterClock / 8.0;
}
