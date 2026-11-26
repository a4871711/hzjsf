import Request from '@/common/utils/request';
import { API_URL } from '@/env';

export async function getStudentCertification() {
    Request.isLogin = true;
    const res = await Request.post('/studentCertification/status');
    if (res.data.code === 1) return res.data;
    throw new Error(res.data.msg || '认证状态获取失败');
}

export async function submitStudentCertification(data) {
    Request.isLogin = true;
    const res = await Request.post('/studentCertification/submit', data);
    if (res.data.code === 1) return res.data;
    throw new Error(res.data.msg || '认证提交失败');
}

export function uploadStudentCertificate(filePath) {
    return new Promise((resolve, reject) => {
        uni.uploadFile({
            url: API_URL + '/studentCertification/upload',
            filePath,
            name: 'file',
            header: { token: uni.getStorageSync('token') },
            success: result => {
                try {
                    const response = JSON.parse(result.data);
                    if (response.code !== 1) throw new Error(response.msg || '照片上传失败');
                    resolve(response.data.photoKey);
                } catch (e) { reject(e); }
            },
            fail: () => reject(new Error('照片上传失败，请检查网络后重试'))
        });
    });
}

// Token 通过请求头传递，证件图片不使用含 Token 的公开 URL。
export function downloadStudentCertificate() {
    return new Promise((resolve, reject) => {
        uni.downloadFile({
            url: API_URL + '/studentCertification/photo',
            header: { token: uni.getStorageSync('token') },
            success: result => {
                if (result.statusCode !== 200 || !result.tempFilePath) { reject(new Error('认证照片读取失败')); return; }
                uni.getImageInfo({
                    src: result.tempFilePath,
                    success: () => resolve(result.tempFilePath),
                    fail: () => reject(new Error('认证照片读取失败，请重新登录后重试'))
                });
            },
            fail: () => reject(new Error('认证照片读取失败'))
        });
    });
}
