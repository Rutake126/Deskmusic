package com.deckmusic.app.data.source.js

/**
 * 提供注入到 Headless WebView 中的洛雪（LX Music）规范环境沙箱与工具集。
 */
object JsRuntimeEnvironment {

    val RUNTIME_POLYFILL_JS: String = """
        (function() {
            // 1. 注入轻量 MD5 算法
            function md5(string) {
                function rotateLeft(lValue, iShiftBits) {
                    return (lValue << iShiftBits) | (lValue >>> (32 - iShiftBits));
                }
                function addUnsigned(lX, lY) {
                    var lX4, lY4, lX8, lY8, lResult;
                    lX8 = (lX & 0x80000000);
                    lY8 = (lY & 0x80000000);
                    lX4 = (lX & 0x40000000);
                    lY4 = (lY & 0x40000000);
                    lResult = (lX & 0x3FFFFFFF) + (lY & 0x3FFFFFFF);
                    if (lX4 & lY4) return (lResult ^ 0x80000000 ^ lX8 ^ lY8);
                    if (lX4 | lY4) {
                        if (lResult & 0x40000000) return (lResult ^ 0xC0000000 ^ lX8 ^ lY8);
                        else return (lResult ^ 0x40000000 ^ lX8 ^ lY8);
                    } else {
                        return (lResult ^ lX8 ^ lY8);
                    }
                }
                function F(x, y, z) { return (x & y) | ((~x) & z); }
                function G(x, y, z) { return (x & z) | (y & (~z)); }
                function H(x, y, z) { return (x ^ y ^ z); }
                function I(x, y, z) { return (y ^ (x | (~z))); }
                function FF(a, b, c, d, x, s, ac) {
                    a = addUnsigned(a, addUnsigned(addUnsigned(F(b, c, d), x), ac));
                    return addUnsigned(rotateLeft(a, s), b);
                }
                function GG(a, b, c, d, x, s, ac) {
                    a = addUnsigned(a, addUnsigned(addUnsigned(G(b, c, d), x), ac));
                    return addUnsigned(rotateLeft(a, s), b);
                }
                function HH(a, b, c, d, x, s, ac) {
                    a = addUnsigned(a, addUnsigned(addUnsigned(H(b, c, d), x), ac));
                    return addUnsigned(rotateLeft(a, s), b);
                }
                function II(a, b, c, d, x, s, ac) {
                    a = addUnsigned(a, addUnsigned(addUnsigned(I(b, c, d), x), ac));
                    return addUnsigned(rotateLeft(a, s), b);
                }
                function convertToWordArray(string) {
                    var lWordCount;
                    var lMessageLength = string.length;
                    var lNumberOfWords_temp1 = lMessageLength + 8;
                    var lNumberOfWords_temp2 = (lNumberOfWords_temp1 - (lNumberOfWords_temp1 % 64)) / 64;
                    var lNumberOfWords = (lNumberOfWords_temp2 + 1) * 16;
                    var lWordArray = Array(lNumberOfWords - 1);
                    var lBytePosition = 0;
                    var lByteCount = 0;
                    while (lByteCount < lMessageLength) {
                        lWordCount = (lByteCount - (lByteCount % 4)) / 4;
                        lBytePosition = (lByteCount % 4) * 8;
                        lWordArray[lWordCount] = (lWordArray[lWordCount] | (string.charCodeAt(lByteCount) << lBytePosition));
                        lByteCount++;
                    }
                    lWordCount = (lByteCount - (lByteCount % 4)) / 4;
                    lBytePosition = (lByteCount % 4) * 8;
                    lWordArray[lWordCount] = lWordArray[lWordCount] | (0x80 << lBytePosition);
                    lWordArray[lNumberOfWords - 2] = lMessageLength << 3;
                    lWordArray[lNumberOfWords - 1] = lMessageLength >>> 29;
                    return lWordArray;
                }
                function wordToHex(lValue) {
                    var WordToHexValue = "", WordToHexValue_temp = "", lByte, lCount;
                    for (lCount = 0; lCount <= 3; lCount++) {
                        lByte = (lValue >>> (lCount * 8)) & 255;
                        WordToHexValue_temp = "0" + lByte.toString(16);
                        WordToHexValue = WordToHexValue + WordToHexValue_temp.substr(WordToHexValue_temp.length - 2, 2);
                    }
                    return WordToHexValue;
                }
                var x = Array();
                var k, AA, BB, CC, DD, a, b, c, d;
                var S11 = 7, S12 = 12, S13 = 17, S14 = 22;
                var S21 = 5, S22 = 9, S23 = 14, S24 = 20;
                var S31 = 4, S32 = 11, S33 = 16, S34 = 23;
                var S41 = 6, S42 = 10, S43 = 15, S44 = 21;
                x = convertToWordArray(string);
                a = 0x67452301; b = 0xEFCDAB89; c = 0x98BADCFE; d = 0x10325476;
                for (k = 0; k < x.length; k += 16) {
                    AA = a; BB = b; CC = c; DD = d;
                    a = FF(a, b, c, d, x[k + 0], S11, 0xD76AA478);
                    d = FF(d, a, b, c, x[k + 1], S12, 0xE8C7B756);
                    c = FF(c, d, a, b, x[k + 2], S13, 0x242070DB);
                    b = FF(b, c, d, a, x[k + 3], S14, 0xC1BDCEEE);
                    a = FF(a, b, c, d, x[k + 4], S11, 0xF57C0FAF);
                    d = FF(d, a, b, c, x[k + 5], S12, 0x4787C62A);
                    c = FF(c, d, a, b, x[k + 6], S13, 0xA8304613);
                    b = FF(b, c, d, a, x[k + 7], S14, 0xFD469501);
                    a = FF(a, b, c, d, x[k + 8], S11, 0x698098D8);
                    d = FF(d, a, b, c, x[k + 9], S12, 0x8B44F7AF);
                    c = FF(c, d, a, b, x[k + 10], S13, 0xFFFF5BB1);
                    b = FF(b, c, d, a, x[k + 11], S14, 0x895CD7BE);
                    a = FF(a, b, c, d, x[k + 12], S11, 0x6B901122);
                    d = FF(d, a, b, c, x[k + 13], S12, 0xFD987193);
                    c = FF(c, d, a, b, x[k + 14], S13, 0xA679438E);
                    b = FF(b, c, d, a, x[k + 15], S14, 0x49B40821);
                    a = GG(a, b, c, d, x[k + 1], S21, 0xF61E2562);
                    d = GG(d, a, b, c, x[k + 6], S22, 0xC040B340);
                    c = GG(c, d, a, b, x[k + 11], S23, 0x265E5A51);
                    b = GG(b, c, d, a, x[k + 0], S24, 0xE9B6C7AA);
                    a = GG(a, b, c, d, x[k + 5], S21, 0xD62F105D);
                    d = GG(d, a, b, c, x[k + 10], S22, 0x2441453);
                    c = GG(c, d, a, b, x[k + 15], S23, 0xD8A1E681);
                    b = GG(b, c, d, a, x[k + 4], S24, 0xE7D3FBC8);
                    a = GG(a, b, c, d, x[k + 9], S21, 0x21E1CDE6);
                    d = GG(d, a, b, c, x[k + 14], S22, 0xC33707D6);
                    c = GG(c, d, a, b, x[k + 3], S23, 0xF4D50D87);
                    b = GG(b, c, d, a, x[k + 8], S24, 0x455A14ED);
                    a = GG(a, b, c, d, x[k + 13], S21, 0xA9E3E905);
                    d = GG(d, a, b, c, x[k + 2], S22, 0xFCEFA3F8);
                    c = GG(c, d, a, b, x[k + 7], S23, 0x676F02D9);
                    b = GG(b, c, d, a, x[k + 12], S24, 0x8D2A4C8A);
                    a = HH(a, b, c, d, x[k + 5], S31, 0xFFFA3942);
                    d = HH(d, a, b, c, x[k + 8], S32, 0x8771F681);
                    c = HH(c, d, a, b, x[k + 11], S33, 0x6D9D6122);
                    b = HH(b, c, d, a, x[k + 14], S34, 0xFDE5380C);
                    a = HH(a, b, c, d, x[k + 1], S31, 0xA4BEEA44);
                    d = HH(d, a, b, c, x[k + 4], S32, 0x4BDECFA9);
                    c = HH(c, d, a, b, x[k + 7], S33, 0xF6BB4B60);
                    b = HH(b, c, d, a, x[k + 10], S34, 0xBEBFBC70);
                    a = HH(a, b, c, d, x[k + 13], S31, 0x289B7EC6);
                    d = HH(d, a, b, c, x[k + 0], S32, 0xEAA127FA);
                    c = HH(c, d, a, b, x[k + 3], S33, 0xD4EF3085);
                    b = HH(b, c, d, a, x[k + 6], S34, 0x4881D05);
                    a = HH(a, b, c, d, x[k + 9], S31, 0xD9D4D039);
                    d = HH(d, a, b, c, x[k + 12], S32, 0xE6DB99E5);
                    c = HH(c, d, a, b, x[k + 15], S33, 0x1FA27CF8);
                    b = HH(b, c, d, a, x[k + 2], S34, 0xC4AC5665);
                    a = II(a, b, c, d, x[k + 0], S41, 0xF4292244);
                    d = II(d, a, b, c, x[k + 7], S42, 0x432AFF97);
                    c = II(c, d, a, b, x[k + 14], S43, 0xAB9423A7);
                    b = II(b, c, d, a, x[k + 5], S44, 0xFC93A039);
                    a = II(a, b, c, d, x[k + 12], S41, 0x655B59C3);
                    d = II(d, a, b, c, x[k + 3], S42, 0x8F0CCC92);
                    c = II(c, d, a, b, x[k + 10], S43, 0xFFEFF47D);
                    b = II(b, c, d, a, x[k + 1], S44, 0x85845DD1);
                    a = II(a, b, c, d, x[k + 8], S41, 0x6FA87E4F);
                    d = II(d, a, b, c, x[k + 15], S42, 0xFE2CE6E0);
                    c = II(c, d, a, b, x[k + 6], S43, 0xA3014314);
                    b = II(b, c, d, a, x[k + 13], S44, 0x4E0811A1);
                    a = II(a, b, c, d, x[k + 4], S41, 0xF7537E82);
                    d = II(d, a, b, c, x[k + 11], S42, 0xBD3AF235);
                    c = II(c, d, a, b, x[k + 2], S43, 0x2AD7D2BB);
                    b = II(b, c, d, a, x[k + 9], S44, 0xEB86D391);
                    a = addUnsigned(a, AA);
                    b = addUnsigned(b, BB);
                    c = addUnsigned(c, CC);
                    d = addUnsigned(d, DD);
                }
                return (wordToHex(a) + wordToHex(b) + wordToHex(c) + wordToHex(d)).toLowerCase();
            }

            // 2. 控制台日志桥接
            var oldLog = console.log;
            var oldWarn = console.warn;
            var oldError = console.error;
            console.log = function() {
                var msg = Array.prototype.slice.call(arguments).map(String).join(' ');
                if (window._nativeBridge && window._nativeBridge.log) window._nativeBridge.log('info', msg);
                if (oldLog) oldLog.apply(console, arguments);
            };
            console.warn = function() {
                var msg = Array.prototype.slice.call(arguments).map(String).join(' ');
                if (window._nativeBridge && window._nativeBridge.log) window._nativeBridge.log('warn', msg);
                if (oldWarn) oldWarn.apply(console, arguments);
            };
            console.error = function() {
                var msg = Array.prototype.slice.call(arguments).map(String).join(' ');
                if (window._nativeBridge && window._nativeBridge.log) window._nativeBridge.log('error', msg);
                if (oldError) oldError.apply(console, arguments);
            };

            // 3. 构建 globalThis.lx
            var EVENT_NAMES = {
                inited: 'inited',
                request: 'request'
            };

            var handlers = {};
            var pendingRequests = {};
            var reqCounter = 0;

            var utils = {
                buffer: {
                    from: function(data, encoding) {
                        if (typeof data === 'string') {
                            if (encoding === 'base64') {
                                var binary = atob(data);
                                var bytes = new Uint8Array(binary.length);
                                for (var i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
                                return bytes;
                            } else if (encoding === 'hex') {
                                var bytes = new Uint8Array(data.length / 2);
                                for (var i = 0; i < data.length; i += 2) {
                                    bytes[i / 2] = parseInt(data.substr(i, 2), 16);
                                }
                                return bytes;
                            } else {
                                return new TextEncoder().encode(data);
                            }
                        }
                        if (data instanceof Uint8Array) return data;
                        if (Array.isArray(data)) return new Uint8Array(data);
                        return new Uint8Array(0);
                    },
                    bufToString: function(buf, format) {
                        if (!buf) return '';
                        var uint8 = (buf instanceof Uint8Array) ? buf : new Uint8Array(buf);
                        if (format === 'hex') {
                            return Array.from(uint8).map(function(b) { return b.toString(16).padStart(2, '0'); }).join('');
                        } else if (format === 'base64') {
                            var binary = '';
                            for (var i = 0; i < uint8.length; i++) binary += String.fromCharCode(uint8[i]);
                            return btoa(binary);
                        } else {
                            return new TextDecoder().decode(uint8);
                        }
                    }
                },
                btoa: function(str) { return window.btoa(str); },
                atob: function(str) { return window.atob(str); },
                crypto: {
                    md5: function(str) { return md5(str); },
                    aesEncrypt: function(data, mode, key, iv) { return data; },
                    randomBytes: function(size) {
                        var arr = new Uint8Array(size);
                        window.crypto.getRandomValues(arr);
                        return Array.from(arr).map(function(b) { return b.toString(16).padStart(2, '0'); }).join('');
                    },
                    rsaEncrypt: function(data, key) { return data; }
                }
            };

            function request(url, options, callback) {
                if (typeof options === 'function') {
                    callback = options;
                    options = {};
                }
                options = options || {};
                var reqId = 'req_' + (++reqCounter) + '_' + Date.now();
                pendingRequests[reqId] = callback;

                var payload = {
                    url: url,
                    method: options.method || 'GET',
                    headers: options.headers || {},
                    body: typeof options.body === 'object' ? JSON.stringify(options.body) : (options.body || options.form || ''),
                    form: options.form || options.formData || null,
                    timeout: options.timeout || 10000
                };

                if (window._nativeBridge && window._nativeBridge.httpFetch) {
                    window._nativeBridge.httpFetch(reqId, JSON.stringify(payload));
                } else if (callback) {
                    callback(new Error('Native network bridge not available'), null, null);
                }

                return function cancelHttp() {
                    delete pendingRequests[reqId];
                };
            }

            window._onHttpFetchResult = function(reqId, errStr, statusCode, headersJson, bodyStr) {
                var cb = pendingRequests[reqId];
                if (!cb) return;
                delete pendingRequests[reqId];

                if (errStr) {
                    cb(new Error(errStr), null, null);
                } else {
                    var headers = {};
                    try { headers = JSON.parse(headersJson); } catch (e) {}
                    var resp = {
                        statusCode: statusCode,
                        headers: headers,
                        body: bodyStr
                    };
                    cb(null, resp, bodyStr);
                }
            };

            var lx = {
                version: '2.0.0',
                EVENT_NAMES: EVENT_NAMES,
                on: function(event, handler) {
                    handlers[event] = handler;
                    console.log('[LX] Registered event handler for: ' + event);
                },
                send: function(event, data) {
                    console.log('[LX] send event: ' + event);
                    if (window._nativeBridge) {
                        if (event === EVENT_NAMES.inited) {
                            window._nativeBridge.postInitResult(true, JSON.stringify(data));
                        } else {
                            window._nativeBridge.postEvent(event, JSON.stringify(data));
                        }
                    }
                },
                request: request,
                utils: utils,
                currentScriptInfo: {
                    name: 'Custom Source',
                    version: '1.0.0',
                    author: 'Unknown',
                    description: ''
                }
            };

            globalThis.lx = lx;
            globalThis["${'$'}lx"] = lx;
            window.lx = lx;
            window["${'$'}lx"] = lx;
            window._lxHandlers = handlers;

            // 4. Native 派发 request (如 musicUrl) 的入口
            window._dispatchLxRequest = function(requestId, source, action, infoStr) {
                try {
                    var handler = window._lxHandlers[EVENT_NAMES.request];
                    if (!handler) {
                        if (window._nativeBridge) window._nativeBridge.postRequestResult(requestId, false, 'No request handler registered in script');
                        return;
                    }
                    var infoObj = {};
                    try { infoObj = JSON.parse(infoStr); } catch (e) {}

                    var p = handler({ source: source, action: action, info: infoObj });
                    Promise.resolve(p).then(function(result) {
                        var finalUrl = '';
                        if (typeof result === 'string') {
                            finalUrl = result;
                        } else if (result && typeof result === 'object') {
                            finalUrl = result.url || (result.data && result.data.url) || '';
                        }
                        if (finalUrl) {
                            if (window._nativeBridge) window._nativeBridge.postRequestResult(requestId, true, finalUrl);
                        } else {
                            if (window._nativeBridge) window._nativeBridge.postRequestResult(requestId, false, 'Empty URL resolved: ' + JSON.stringify(result));
                        }
                    }).catch(function(err) {
                        var errMsg = err ? (err.message || String(err)) : 'Unknown JS error';
                        if (window._nativeBridge) window._nativeBridge.postRequestResult(requestId, false, errMsg);
                    });
                } catch (err) {
                    var errMsg = err ? (err.message || String(err)) : 'Exception dispatching request';
                    if (window._nativeBridge) window._nativeBridge.postRequestResult(requestId, false, errMsg);
                }
            };
        })();
    """.trimIndent()
}
