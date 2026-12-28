#include <napi/native_api.h>
#include <CryptoArchitectureKit/crypto_digest.h>
#include <functional>
#include <string>
#include <imageknife.h>

namespace {
using ImageKnifePro::ImageSource;

// 文件键会直接用作文件名，避免路径分隔符、签名参数和超长文件名落盘。
std::string FileName(std::string key)
{
    OH_CryptoDigest *digest = nullptr;
    if (OH_CryptoDigest_Create("SHA256", &digest) != CRYPTO_SUCCESS) {
        return std::to_string(std::hash<std::string>{}(key));
    }
    Crypto_DataBlob input{reinterpret_cast<uint8_t *>(key.data()), key.size()};
    Crypto_DataBlob output{};
    std::string name;
    if (OH_CryptoDigest_Update(digest, &input) == CRYPTO_SUCCESS &&
        OH_CryptoDigest_Final(digest, &output) == CRYPTO_SUCCESS) {
        constexpr char hex[] = "0123456789abcdef";
        for (size_t i = 0; i < output.len; ++i) {
            name += hex[output.data[i] >> 4];
            name += hex[output.data[i] & 15];
        }
        OH_Crypto_FreeDataBlob(&output);
    }
    OH_DigestCrypto_Destroy(digest);
    return name.empty() ? std::to_string(std::hash<std::string>{}(key)) : name;
}

// ImageKnifePro 默认把签名追加到完整 URL。仅对应用明确标记的资源用稳定标识替代 URL。
std::string SourceKey(const ImageSource *source, const std::string &signature)
{
    if (signature.rfind("lazynotes:", 0) == 0) {
        return signature;
    }
    return (source ? source->ToString() : "") + '\0' + signature;
}

class AppImageKeys final : public ImageKnifePro::CacheKeyGenerator {
public:
    std::string GenerateFileKey(const ImageSource *source, const std::string &signature) override
    {
        return FileName(SourceKey(source, signature));
    }

    std::string GenerateMemoryKey(MemoryKeyParams &params) override
    {
        // 内存键也用于并发请求合并，不能让缩略图和大图共用解码结果。
        return SourceKey(params.imageSource, params.signature) + '\0' + params.downSamplingInfo + '\0' +
            params.transformationInfo + '\0' + std::to_string(static_cast<int>(params.type)) + ':' +
            std::to_string(params.isAnimator) + ':' + std::to_string(params.colorMode) + ':' +
            std::to_string(static_cast<int>(params.orientation)) + ':' +
            std::to_string(static_cast<int>(params.dynamicRange));
    }
};

napi_value RegisterImageKeys(napi_env, napi_value exports)
{
    // 注册后由图片库接管对象。后台线程只读请求参数，不回调 ArkTS。
    ImageKnifePro::ImageKnife::GetInstance().SetCacheKeyGenerator(new AppImageKeys());
    return exports;
}
}

NAPI_MODULE(imagecache, RegisterImageKeys)
