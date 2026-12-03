#ifdef VVA_STORE_F16
#define vva_store_t float16_t
#define vva_wt_t f16vec4
// Many GPUs (Adreno among them) convert float to float16 by rounding toward zero. That shaves every stored
// activation a little, the bias adds up through the whole network, and on an Adreno 642L it made the
// error about 4x larger than round-to-nearest. Rounding to the nearest fp16 value here first makes the
// conversion exact, whatever rounding mode the GPU uses.
float vva_round_half(float v) {
    int b = floatBitsToInt(v);
    b += 0x0FFF + ((b >> 13) & 1);
    b &= ~0x1FFF;
    return intBitsToFloat(b);
}
#define vva_store(v) vva_store_t(vva_round_half(v))
#else
#define vva_store_t float
#define vva_wt_t vec4
#define vva_store(v) vva_store_t(v)
#endif
#define vva_real float
#define vva_vec4 vec4
