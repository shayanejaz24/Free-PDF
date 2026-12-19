package com.example.freepdf.engine

import android.graphics.RectF
import com.example.freepdf.model.DigitalSignatureInfo
import com.example.freepdf.model.EncryptionKeyLength
import com.example.freepdf.model.NormalizedRect
import com.example.freepdf.model.PdfPermissionsConfig
import com.example.freepdf.model.PdfSecurityInspection
import com.example.freepdf.model.SanitizeOptions
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.PDSignature
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.SignatureInterface
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions
import com.example.freepdf.model.SignatureTrustStatus
import com.tom_roush.pdfbox.pdmodel.PDPage
import org.bouncycastle.asn1.ASN1EncodableVector
import org.bouncycastle.asn1.ASN1InputStream
import org.bouncycastle.asn1.DERSet
import org.bouncycastle.asn1.cms.Attribute
import org.bouncycastle.asn1.cms.AttributeTable
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cert.jcajce.JcaCertStore
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.cms.CMSProcessableByteArray
import org.bouncycastle.cms.CMSSignedData
import org.bouncycastle.cms.CMSSignedDataGenerator
import org.bouncycastle.cms.SignerInformation
import org.bouncycastle.cms.SignerInformationStore
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder
import org.bouncycastle.tsp.TSPAlgorithms
import org.bouncycastle.tsp.TimeStampRequestGenerator
import org.bouncycastle.tsp.TimeStampResponse
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.net.URL
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.Certificate
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

class PdfPasswordRequiredException(
    val encryptedTempFile: File,
    val displayName: String,
    cause: Throwable? = null
) : IllegalStateException("Password required to unlock '$displayName'.", cause)

data class CertificateAliasInfo(
    val alias: String,
    val subjectDn: String,
    val issuerDn: String,
    val validUntilEpochMs: Long
)

data class DigitalSignRequest(
    val pkcs12File: File,
    val keystorePassword: String,
    val alias: String? = null,
    val signerDisplayName: String,
    val reason: String,
    val location: String,
    val placeVisibleStamp: Boolean = true,
    val visiblePageIndex: Int = 0,
    val visibleBounds: NormalizedRect = NormalizedRect(0.58f, 0.82f, 0.94f, 0.93f),
    val tsaUrl: String? = null
)

/**
 * On-device Phase 5 PDF Security Engine:
 * - AES-256 / AES-128 encryption & granular permissions
 * - Password detection & decryption (User or Owner password)
 * - Security & hidden-data inspection
 * - Metadata stripping & document sanitization
 * - PKCS#12 (.p12 / .pfx) cryptographic PDF digital signing & self-signed dev cert generation
 */
object PdfSecurityEngine {

    fun isUserPasswordProtected(file: File): Boolean {
        return try {
            PDDocument.load(file).use { false }
        } catch (_: InvalidPasswordException) {
            true
        }
    }

    fun decryptPdfFile(
        encryptedSource: File,
        unlockedTarget: File,
        password: String
    ) {
        PDDocument.load(encryptedSource, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            unlockedTarget.parentFile?.mkdirs()
            doc.save(unlockedTarget)
        }
    }

    fun protectPdf(
        sourceFile: File,
        outputStream: OutputStream,
        userPassword: String,
        ownerPassword: String,
        keyLength: EncryptionKeyLength,
        permissions: PdfPermissionsConfig
    ) {
        PDDocument.load(sourceFile).use { doc ->
            applyProtectionPolicy(
                doc = doc,
                userPassword = userPassword,
                ownerPassword = ownerPassword,
                keyLength = keyLength,
                permissions = permissions
            )
            doc.save(outputStream)
        }
    }

    fun applyProtectionPolicy(
        doc: PDDocument,
        userPassword: String,
        ownerPassword: String,
        keyLength: EncryptionKeyLength,
        permissions: PdfPermissionsConfig
    ) {
        val ap = AccessPermission().apply {
            setCanPrint(permissions.canPrint)
            setCanPrintDegraded(permissions.canPrint)
            setCanModify(permissions.canModify)
            setCanExtractContent(permissions.canCopyContent)
            setCanFillInForm(permissions.canFillForms)
            setCanModifyAnnotations(permissions.canAnnotate)
            setCanExtractForAccessibility(permissions.canExtractAccessibility)
            setCanAssembleDocument(permissions.canAssemble)
        }
        val effectiveOwner = ownerPassword.ifBlank {
            userPassword.ifBlank { UUID.randomUUID().toString() }
        }
        val policy = StandardProtectionPolicy(effectiveOwner, userPassword, ap).apply {
            encryptionKeyLength = keyLength.bits
            isPreferAES = true
        }
        doc.protect(policy)
    }

    fun inspectSecurity(file: File): PdfSecurityInspection {
        PDDocument.load(file).use { doc ->
            val enc = doc.encryption
            val ap = doc.currentAccessPermission
            val info = doc.documentInformation
            val infoCount = info?.cosObject?.keySet()?.size ?: 0
            val catalog = doc.documentCatalog
            val hasXmp = catalog?.metadata != null || catalog?.cosObject?.containsKey(COSName.METADATA) == true
            val hasJsOrActions = catalog?.openAction != null ||
                catalog?.actions != null ||
                catalog?.names?.javaScript != null
            val attachmentCount = runCatching { catalog?.names?.embeddedFiles?.names?.size ?: 0 }.getOrDefault(0)
            var annCount = 0
            for (p in 0 until doc.numberOfPages) {
                annCount += runCatching { doc.getPage(p).annotations.size }.getOrDefault(0)
            }
            var bmCount = 0
            var node = catalog?.documentOutline?.firstChild
            while (node != null && bmCount < 500) {
                bmCount++
                node = node.nextSibling
            }

            val totalBytes = file.length()
            val signatures = doc.signatureDictionaries.mapIndexed { idx, sig ->
                val br = sig.byteRange
                val coversWhole = if (br != null && br.size == 4 && totalBytes > 0L) {
                    (br[2].toLong() + br[3].toLong()) == totalBytes
                } else {
                    false
                }
                val verification = verifyPdfSignature(file, sig, coversWhole)
                DigitalSignatureInfo(
                    fieldName = "Signature #${idx + 1}",
                    signerName = sig.name.orEmpty().ifBlank { verification.fallbackSignerCn ?: "Unknown Signer" },
                    reason = sig.reason.orEmpty(),
                    location = sig.location.orEmpty(),
                    signDateEpochMs = sig.signDate?.timeInMillis,
                    subFilter = sig.subFilter.orEmpty(),
                    filter = sig.filter.orEmpty(),
                    coversWholeDocument = coversWhole,
                    trustStatus = verification.status,
                    hasTimestamp = verification.hasTimestamp,
                    verificationSummary = verification.summary
                )
            }

            return PdfSecurityInspection(
                isEncrypted = doc.isEncrypted,
                keyLengthBits = if (doc.isEncrypted) (enc?.length ?: 128) else 0,
                canPrint = ap?.canPrint() ?: true,
                canModify = ap?.canModify() ?: true,
                canCopyContent = ap?.canExtractContent() ?: true,
                canFillForms = ap?.canFillInForm() ?: true,
                metadataFieldCount = infoCount,
                hasXmpMetadata = hasXmp,
                hasJavaScriptOrActions = hasJsOrActions,
                attachmentCount = attachmentCount,
                annotationCount = annCount,
                bookmarkCount = bmCount,
                digitalSignatures = signatures
            )
        }
    }

    fun sanitizeDocument(
        sourceFile: File,
        targetFile: File,
        options: SanitizeOptions
    ) {
        PDDocument.load(sourceFile).use { doc ->
            val catalog = doc.documentCatalog

            if (options.removeDocumentInfo) {
                doc.documentInformation.cosObject.clear()
                doc.documentInformation = PDDocumentInformation()
            }
            if (options.removeXmpMetadata) {
                catalog.metadata = null
                catalog.cosObject.removeItem(COSName.METADATA)
            }
            if (options.removeJavaScriptAndActions) {
                catalog.openAction = null
                catalog.cosObject.removeItem(COSName.OPEN_ACTION)
                catalog.cosObject.removeItem(COSName.AA)
                catalog.names?.let { names ->
                    names.cosObject.removeItem(COSName.JAVA_SCRIPT)
                }
            }
            if (options.removeEmbeddedAttachments) {
                catalog.names?.let { names ->
                    names.cosObject.removeItem(COSName.EMBEDDED_FILES)
                }
            }
            if (options.removeBookmarks) {
                catalog.documentOutline = null
                catalog.cosObject.removeItem(COSName.OUTLINES)
            }
            for (i in 0 until doc.numberOfPages) {
                val page = doc.getPage(i)
                if (options.removePageThumbnails) {
                    page.cosObject.removeItem(COSName.THUMB)
                }
                if (options.removeAnnotations) {
                    page.annotations.clear()
                }
                if (options.removeJavaScriptAndActions) {
                    page.cosObject.removeItem(COSName.AA)
                }
            }

            targetFile.parentFile?.mkdirs()
            doc.save(targetFile)
        }
    }

    fun createSelfSignedPkcs12(
        outputFile: File,
        commonName: String,
        organization: String,
        password: String
    ): CertificateAliasInfo {
        val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val keyPair = kpg.generateKeyPair()
        val now = Date()
        val validYearsMs = 365L * 3 * 24L * 60L * 60L * 1000L
        val notAfter = Date(now.time + validYearsMs)
        val cleanCn = sanitizeDnValue(commonName.ifBlank { "FreePDF Local Signer" })
        val cleanOrg = sanitizeDnValue(organization.ifBlank { "FreePDF On-Device" })
        val dn = X500Name("CN=$cleanCn, O=$cleanOrg, C=US")

        val certBuilder = JcaX509v3CertificateBuilder(
            dn,
            BigInteger.valueOf(System.currentTimeMillis()),
            now,
            notAfter,
            dn,
            keyPair.public
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
        val holder = certBuilder.build(signer)
        val cert = JcaX509CertificateConverter().getCertificate(holder)

        val alias = "freepdf_signer"
        val passChars = password.toCharArray()
        val keyStore = KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setKeyEntry(alias, keyPair.private, passChars, arrayOf(cert))
        }
        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { out ->
            keyStore.store(out, passChars)
        }

        return CertificateAliasInfo(
            alias = alias,
            subjectDn = cert.subjectX500Principal.name,
            issuerDn = cert.issuerX500Principal.name,
            validUntilEpochMs = cert.notAfter.time
        )
    }

    fun inspectPkcs12(p12File: File, password: String): CertificateAliasInfo {
        val keyStore = KeyStore.getInstance("PKCS12")
        FileInputStream(p12File).use { keyStore.load(it, password.toCharArray()) }
        val alias = keyStore.aliases().toList().firstOrNull { keyStore.isKeyEntry(it) }
            ?: error("No signing private key entry found in PKCS#12 keystore.")
        val cert = keyStore.getCertificate(alias) as? X509Certificate
            ?: error("Selected certificate entry '$alias' is not an X.509 certificate.")
        return CertificateAliasInfo(
            alias = alias,
            subjectDn = cert.subjectX500Principal.name,
            issuerDn = cert.issuerX500Principal.name,
            validUntilEpochMs = cert.notAfter.time
        )
    }

    fun signPdfWithCertificate(
        sourceFile: File,
        targetFile: File,
        request: DigitalSignRequest
    ): DigitalSignatureInfo {
        val keyStore = KeyStore.getInstance("PKCS12")
        val passChars = request.keystorePassword.toCharArray()
        FileInputStream(request.pkcs12File).use { keyStore.load(it, passChars) }
        val alias = request.alias?.takeIf { it.isNotBlank() && keyStore.isKeyEntry(it) }
            ?: keyStore.aliases().toList().firstOrNull { keyStore.isKeyEntry(it) }
            ?: error("No private key entry found in certificate file.")
        val privateKey = keyStore.getKey(alias, passChars) as? PrivateKey
            ?: error("Could not unlock private key for alias '$alias'.")
        val certChain = keyStore.getCertificateChain(alias)
            ?: error("Missing certificate chain for alias '$alias'.")
        val signingCert = certChain.firstOrNull() as? X509Certificate
            ?: error("Certificate is not an X.509 certificate.")

        val tempPrepared = if (request.placeVisibleStamp) {
            File(targetFile.parentFile ?: sourceFile.parentFile, "tmp_presign_${UUID.randomUUID().toString().take(8)}.pdf")
        } else {
            sourceFile
        }

        try {
            if (request.placeVisibleStamp) {
                PDDocument.load(sourceFile).use { doc ->
                    val pIdx = request.visiblePageIndex.coerceIn(0, (doc.numberOfPages - 1).coerceAtLeast(0))
                    val page = doc.getPage(pIdx)
                    val box = page.cropBox ?: page.mediaBox ?: PDRectangle.LETTER
                    val rect = PdfAnnotationEngine.normalizedToPdfRect(request.visibleBounds, box)
                    drawVisibleSignatureBadge(
                        doc = doc,
                        page = page,
                        rect = rect,
                        signerName = request.signerDisplayName.ifBlank { signingCert.subjectX500Principal.name },
                        reason = request.reason,
                        date = Date()
                    )
                    doc.save(tempPrepared)
                }
            }

            val signTime = Calendar.getInstance()
            val signerLabel = request.signerDisplayName.ifBlank { signingCert.subjectX500Principal.name }
            PDDocument.load(tempPrepared).use { doc ->
                val signature = PDSignature().apply {
                    setFilter(PDSignature.FILTER_ADOBE_PPKLITE)
                    setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED)
                    setName(signerLabel)
                    setReason(request.reason.ifBlank { "Approved & Digitally Signed" })
                    setLocation(request.location.ifBlank { "On-Device (FreePDF)" })
                    setSignDate(signTime)
                }

                val sigOptions = SignatureOptions().apply {
                    setPreferredSignatureSize(SignatureOptions.DEFAULT_SIGNATURE_SIZE * 2)
                }

                val cleanTsaUrl = request.tsaUrl?.trim()?.takeIf { it.isNotEmpty() }
                if (cleanTsaUrl != null && !cleanTsaUrl.startsWith("https://", ignoreCase = true)) {
                    error("Timestamp server URL must use HTTPS.")
                }

                var appliedTimestamp = false
                val signerImpl = object : SignatureInterface {
                    override fun sign(content: InputStream): ByteArray {
                        val dataBytes = content.readBytes()
                        val gen = CMSSignedDataGenerator()
                        val contentSigner = JcaContentSignerBuilder("SHA256withRSA").build(privateKey)
                        gen.addSignerInfoGenerator(
                            JcaSignerInfoGeneratorBuilder(
                                JcaDigestCalculatorProviderBuilder().build()
                            ).build(contentSigner, signingCert)
                        )
                        val certList = mutableListOf<Certificate>()
                        certChain.forEach { certList.add(it) }
                        gen.addCertificates(JcaCertStore(certList))
                        var cmsData = gen.generate(CMSProcessableByteArray(dataBytes), false)
                        if (cleanTsaUrl != null) {
                            cmsData = attachRfc3161Timestamp(cmsData, cleanTsaUrl)
                            appliedTimestamp = true
                        }
                        return cmsData.encoded
                    }
                }

                doc.addSignature(signature, signerImpl, sigOptions)
                targetFile.parentFile?.mkdirs()
                FileOutputStream(targetFile).use { out ->
                    doc.saveIncremental(out)
                }
                sigOptions.close()
                appliedTimestamp
            }

            val finalInfo = runCatching { inspectSecurity(targetFile).digitalSignatures.lastOrNull() }.getOrNull()
            return finalInfo ?: DigitalSignatureInfo(
                fieldName = "Digital Signature",
                signerName = signerLabel,
                reason = request.reason.ifBlank { "Approved & Digitally Signed" },
                location = request.location.ifBlank { "On-Device (FreePDF)" },
                signDateEpochMs = signTime.timeInMillis,
                subFilter = PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED.name,
                filter = PDSignature.FILTER_ADOBE_PPKLITE.name,
                coversWholeDocument = true,
                trustStatus = SignatureTrustStatus.VALID_SELF_SIGNED,
                hasTimestamp = !request.tsaUrl.isNullOrBlank(),
                verificationSummary = "Signed locally with ${signingCert.subjectX500Principal.name}"
            )
        } finally {
            if (request.placeVisibleStamp) {
                runCatching { tempPrepared.delete() }
            }
        }
    }

    private data class SignatureVerificationOutcome(
        val status: SignatureTrustStatus,
        val hasTimestamp: Boolean,
        val summary: String,
        val fallbackSignerCn: String? = null
    )

    @Suppress("UNCHECKED_CAST")
    private fun verifyPdfSignature(
        file: File,
        sig: PDSignature,
        coversWholeDocument: Boolean
    ): SignatureVerificationOutcome {
        return runCatching {
            val signedBytes = FileInputStream(file).use { fis -> sig.getSignedContent(fis) }
            val cmsBytes = FileInputStream(file).use { fis -> sig.getContents(fis) }
            if (cmsBytes.isEmpty()) {
                return@runCatching SignatureVerificationOutcome(
                    status = SignatureTrustStatus.UNVERIFIED,
                    hasTimestamp = false,
                    summary = "Signature dictionary contains no CMS payload."
                )
            }

            val cms = CMSSignedData(CMSProcessableByteArray(signedBytes), cmsBytes)
            val signers = cms.signerInfos.signers
            val signerInfo = signers.firstOrNull() as? SignerInformation
                ?: return@runCatching SignatureVerificationOutcome(
                    status = SignatureTrustStatus.INVALID_TAMPERED,
                    hasTimestamp = false,
                    summary = "No SignerInfo structure found in CMS payload."
                )

            val hasTimestamp = signerInfo.unsignedAttributes
                ?.get(PKCSObjectIdentifiers.id_aa_signatureTimeStampToken) != null

            val certStore = cms.certificates
            val allHolders = (certStore.getMatches(null) as Collection<*>)
                .filterIsInstance<X509CertificateHolder>()
            val signerHolder = allHolders.firstOrNull { holder ->
                runCatching { signerInfo.sid.match(holder) }.getOrDefault(false)
            } ?: allHolders.firstOrNull()
                ?: return@runCatching SignatureVerificationOutcome(
                    status = SignatureTrustStatus.UNVERIFIED,
                    hasTimestamp = hasTimestamp,
                    summary = "Signing certificate is missing from CMS store."
                )

            val converter = JcaX509CertificateConverter()
            val signerCert = converter.getCertificate(signerHolder)
            val verifier = JcaSimpleSignerInfoVerifierBuilder().build(signerHolder)
            val cryptoValid = runCatching { signerInfo.verify(verifier) }.getOrDefault(false)

            val signerCn = signerCert.subjectX500Principal.name
                .substringAfter("CN=", "")
                .substringBefore(",")
                .ifBlank { signerCert.subjectX500Principal.name }

            if (!cryptoValid) {
                return@runCatching SignatureVerificationOutcome(
                    status = SignatureTrustStatus.INVALID_TAMPERED,
                    hasTimestamp = hasTimestamp,
                    summary = "Document bytes were modified after signing (CMS digest mismatch).",
                    fallbackSignerCn = signerCn
                )
            }

            val allCerts = (certStore.getMatches(null) as Collection<X509CertificateHolder>)
                .mapNotNull { runCatching { converter.getCertificate(it) }.getOrNull() }
                .distinct()
            val orderedChain = buildList {
                add(signerCert)
                allCerts.filter { it != signerCert }.forEach { add(it) }
            }.toTypedArray()

            val trustedBySystemCa = checkTrustedAgainstSystemRoots(orderedChain)
            val isSelfSigned = signerCert.issuerX500Principal == signerCert.subjectX500Principal

            val status = when {
                trustedBySystemCa && coversWholeDocument -> SignatureTrustStatus.TRUSTED_CA
                trustedBySystemCa -> SignatureTrustStatus.TRUSTED_CA
                isSelfSigned || coversWholeDocument -> SignatureTrustStatus.VALID_SELF_SIGNED
                else -> SignatureTrustStatus.UNVERIFIED
            }

            val summary = buildString {
                when (status) {
                    SignatureTrustStatus.TRUSTED_CA -> append("CMS signature verified & anchored to system Root CA")
                    SignatureTrustStatus.VALID_SELF_SIGNED -> append("CMS integrity verified (self-signed / local trust)")
                    SignatureTrustStatus.UNVERIFIED -> append("CMS signature verified; issuer not in system trust store")
                    SignatureTrustStatus.INVALID_TAMPERED -> append("CMS digest mismatch")
                }
                if (!coversWholeDocument) append(" · incremental bytes added after signing")
                if (hasTimestamp) append(" · RFC 3161 timestamped")
            }

            SignatureVerificationOutcome(
                status = status,
                hasTimestamp = hasTimestamp,
                summary = summary,
                fallbackSignerCn = signerCn
            )
        }.getOrElse { err ->
            SignatureVerificationOutcome(
                status = SignatureTrustStatus.UNVERIFIED,
                hasTimestamp = false,
                summary = "Could not inspect CMS payload: ${err.localizedMessage ?: "unknown format"}"
            )
        }
    }

    private fun checkTrustedAgainstSystemRoots(chain: Array<X509Certificate>): Boolean {
        if (chain.isEmpty()) return false
        return runCatching {
            val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            tmf.init(null as KeyStore?)
            val x509Tm = tmf.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
                ?: return@runCatching false
            x509Tm.checkClientTrusted(chain, "RSA")
            true
        }.getOrDefault(false)
    }

    private fun attachRfc3161Timestamp(
        cmsData: CMSSignedData,
        tsaUrl: String
    ): CMSSignedData {
        val signerInfo = cmsData.signerInfos.signers.firstOrNull() as? SignerInformation
            ?: return cmsData
        val sigDigest = MessageDigest.getInstance("SHA-256").digest(signerInfo.signature)
        val tsReq = TimeStampRequestGenerator().apply {
            setCertReq(true)
        }.generate(TSPAlgorithms.SHA256, sigDigest, BigInteger.valueOf(System.nanoTime()))

        val conn = (URL(tsaUrl).openConnection() as? HttpsURLConnection)
            ?: error("TSA URL must use HTTPS.")
        val responseBytes = try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/timestamp-query")
            conn.outputStream.use { it.write(tsReq.encoded) }
            if (conn.responseCode !in 200..299) {
                error("TSA server responded with HTTP ${conn.responseCode}.")
            }
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }

        val tsResp = TimeStampResponse(responseBytes)
        tsResp.validate(tsReq)
        val token = tsResp.timeStampToken ?: error("TSA response did not include a timestamp token.")
        val tokenPrimitive = ASN1InputStream(token.encoded).use { it.readObject() }

        val unsignedVec = ASN1EncodableVector()
        signerInfo.unsignedAttributes?.toASN1EncodableVector()?.let { existing ->
            for (i in 0 until existing.size()) {
                unsignedVec.add(existing.get(i))
            }
        }
        unsignedVec.add(Attribute(PKCSObjectIdentifiers.id_aa_signatureTimeStampToken, DERSet(tokenPrimitive)))
        val updatedSigner = SignerInformation.replaceUnsignedAttributes(signerInfo, AttributeTable(unsignedVec))

        val replacementSigners = cmsData.signerInfos.signers.map { s ->
            val si = s as SignerInformation
            if (si == signerInfo) updatedSigner else si
        }
        return CMSSignedData.replaceSigners(cmsData, SignerInformationStore(replacementSigners))
    }

    private fun drawVisibleSignatureBadge(
        doc: PDDocument,
        page: com.tom_roush.pdfbox.pdmodel.PDPage,
        rect: PDRectangle,
        signerName: String,
        reason: String,
        date: Date
    ) {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(date)
        PDPageContentStream(
            doc,
            page,
            PDPageContentStream.AppendMode.APPEND,
            true,
            true
        ).use { cs ->
            cs.setNonStrokingColor(239, 246, 255)
            cs.addRect(rect.lowerLeftX, rect.lowerLeftY, rect.width, rect.height)
            cs.fill()

            cs.setStrokingColor(37, 99, 235)
            cs.setLineWidth(1.25f)
            cs.addRect(rect.lowerLeftX, rect.lowerLeftY, rect.width, rect.height)
            cs.stroke()

            val lines = listOfNotNull(
                "DIGITALLY SIGNED BY",
                sanitizeAscii(signerName).take(32),
                reason.takeIf { it.isNotBlank() }?.let { sanitizeAscii(it).take(34) },
                "Date: $dateStr"
            )
            var y = rect.upperRightY - 12f
            lines.forEachIndexed { idx, line ->
                if (y > rect.lowerLeftY + 4f) {
                    cs.beginText()
                    cs.setFont(
                        if (idx == 0) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA,
                        if (idx == 0) 7.5f else 8.5f
                    )
                    cs.setNonStrokingColor(
                        if (idx == 0) 37 else 15,
                        if (idx == 0) 99 else 23,
                        if (idx == 0) 235 else 42
                    )
                    cs.newLineAtOffset(rect.lowerLeftX + 6f, y)
                    cs.showText(line)
                    cs.endText()
                }
                y -= 11f
            }
        }
    }

    private fun sanitizeDnValue(input: String): String =
        input.replace(",", " ").replace("=", " ").trim()

    private fun sanitizeAscii(input: String): String =
        input.map { if (it.code in 32..126) it else ' ' }.joinToString("")
}
