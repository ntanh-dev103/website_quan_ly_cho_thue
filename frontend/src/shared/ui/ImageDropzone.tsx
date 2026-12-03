import { useCallback, useId, useRef, useState } from 'react';
import imageCompression from 'browser-image-compression';
import { UploadCloud, X, CheckCircle2, AlertCircle } from 'lucide-react';
import { cn } from '@/shared/lib/utils';
import { toast } from 'sonner';

interface ImageDropzoneProps {
  maxFiles?: number;
  value?: string[];
  onChange?: (urls: string[]) => void;
  className?: string;
}

interface UploadingFile {
  id: string;
  file: File;
  preview: string;
  progress: number;
  status: 'compressing' | 'done' | 'error';
  errorMsg?: string;
  finalSize?: string;
}

const MAX_FILE_MB = 10;

export function ImageDropzone({ maxFiles = 5, value = [], onChange, className }: ImageDropzoneProps) {
  const inputId = useId();
  const inputRef = useRef<HTMLInputElement>(null);
  const [uploads, setUploads] = useState<UploadingFile[]>([]);
  const [isDragActive, setIsDragActive] = useState(false);

  const currentTotal = value.length + uploads.length;
  const isFull = currentTotal >= maxFiles;

  const processFiles = useCallback(
    async (files: FileList | File[]) => {
      const incoming = Array.from(files);

      if (currentTotal + incoming.length > maxFiles) {
        toast.error(`Chỉ được tải lên tối đa ${maxFiles} ảnh.`);
        return;
      }

      const created: UploadingFile[] = incoming.map((file) => ({
        id: `${file.name}-${file.size}-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
        file,
        preview: URL.createObjectURL(file),
        progress: 0,
        status: file.size > MAX_FILE_MB * 1024 * 1024 ? 'error' : 'compressing',
        errorMsg: file.size > MAX_FILE_MB * 1024 * 1024 ? `Ảnh vượt quá ${MAX_FILE_MB}MB` : undefined,
      }));

      setUploads((prev) => [...prev, ...created]);

      const acceptedPreviews: string[] = [];

      for (const item of created) {
        if (item.status === 'error') continue;

        try {
          // Nén thật bằng browser-image-compression (đã có trong dependencies)
          const compressed = await imageCompression(item.file, {
            maxSizeMB: 0.5,
            maxWidthOrHeight: 1600,
            useWebWorker: true,
            onProgress: (percent: number) => {
              setUploads((prev) =>
                prev.map((u) => (u.id === item.id ? { ...u, progress: percent } : u))
              );
            },
          });

          setUploads((prev) =>
            prev.map((u) =>
              u.id === item.id
                ? {
                    ...u,
                    status: 'done',
                    progress: 100,
                    finalSize: `${Math.max(1, Math.round(compressed.size / 1024))}KB`,
                  }
                : u
            )
          );
          acceptedPreviews.push(item.preview);
        } catch {
          setUploads((prev) =>
            prev.map((u) =>
              u.id === item.id
                ? { ...u, status: 'error', errorMsg: 'Không xử lý được ảnh này' }
                : u
            )
          );
        }
      }

      if (onChange && acceptedPreviews.length > 0) {
        onChange([...value, ...acceptedPreviews]);
      }
    },
    [currentTotal, maxFiles, onChange, value]
  );

  const handleDrop = (e: React.DragEvent) => {
    e.preventDefault();
    setIsDragActive(false);
    if (e.dataTransfer.files?.length) processFiles(e.dataTransfer.files);
  };

  const handleFileInput = (e: React.ChangeEvent<HTMLInputElement>) => {
    if (e.target.files?.length) processFiles(e.target.files);
    // Cho phép chọn lại đúng file vừa xoá
    e.target.value = '';
  };

  const removeImage = (idToRemove: string, isUploaded: boolean) => {
    if (isUploaded) {
      onChange?.(value.filter((url) => url !== idToRemove));
      return;
    }
    setUploads((prev) => {
      const target = prev.find((u) => u.id === idToRemove);
      // Giải phóng object URL để tránh rò rỉ bộ nhớ
      if (target) URL.revokeObjectURL(target.preview);
      return prev.filter((u) => u.id !== idToRemove);
    });
  };

  return (
    <div className={cn('space-y-4', className)}>
      <button
        type="button"
        disabled={isFull}
        onClick={() => inputRef.current?.click()}
        onDragOver={(e) => {
          e.preventDefault();
          setIsDragActive(true);
        }}
        onDragLeave={(e) => {
          e.preventDefault();
          setIsDragActive(false);
        }}
        onDrop={handleDrop}
        aria-describedby={`${inputId}-hint`}
        className={cn(
          'relative w-full border-2 border-dashed rounded-2xl p-8 flex flex-col items-center justify-center text-center transition-colors cursor-pointer',
          'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary-500 focus-visible:ring-offset-2',
          isDragActive ? 'border-primary-500 bg-primary-50' : 'border-gray-300 hover:border-gray-400 bg-gray-50',
          isFull && 'opacity-50 cursor-not-allowed'
        )}
      >
        <div className="p-4 bg-white rounded-full shadow-sm border border-gray-100 mb-4">
          <UploadCloud className="h-8 w-8 text-primary-500" aria-hidden="true" />
        </div>
        <h4 className="text-sm font-semibold text-gray-900 mb-1">
          Kéo thả ảnh vào đây, hoặc chọn ảnh
        </h4>
        <p className="text-xs text-gray-600 mb-2">Hỗ trợ JPG, PNG (Tối đa {MAX_FILE_MB}MB)</p>
        <p id={`${inputId}-hint`} className="text-xs font-medium text-gray-600">
          Đã tải lên {currentTotal}/{maxFiles} ảnh
        </p>
      </button>

      {/* Input ẩn nhưng vẫn nằm trong DOM và có id duy nhất cho mỗi instance */}
      <input
        ref={inputRef}
        id={inputId}
        type="file"
        multiple
        accept="image/*"
        className="sr-only"
        onChange={handleFileInput}
        disabled={isFull}
      />

      {(value.length > 0 || uploads.length > 0) && (
        <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 gap-4">
          {value.map((url, idx) => (
            <div key={`val-${idx}`} className="relative group aspect-square rounded-xl overflow-hidden bg-gray-100 border border-gray-200">
              <img src={url} alt={`Ảnh đã tải lên ${idx + 1}`} className="w-full h-full object-cover" />
              <button
                type="button"
                onClick={() => removeImage(url, true)}
                className="absolute top-2 right-2 bg-black/50 text-white p-2 rounded-full opacity-100 md:opacity-0 md:group-hover:opacity-100 md:focus-visible:opacity-100 transition-opacity"
                aria-label={`Xoá ảnh ${idx + 1}`}
              >
                <X className="h-4 w-4" aria-hidden="true" />
              </button>
            </div>
          ))}

          {uploads.map((item) => (
            <div key={item.id} className="relative aspect-square rounded-xl overflow-hidden bg-gray-100 border border-gray-200">
              <img
                src={item.preview}
                alt={item.file.name}
                className={cn('w-full h-full object-cover', item.status !== 'done' && 'opacity-50 grayscale')}
              />

              <div className="absolute inset-0 flex flex-col items-center justify-center bg-white/40 backdrop-blur-[2px] p-2 text-center">
                {item.status === 'compressing' && (
                  <>
                    <div className="h-5 w-5 border-2 border-gray-300 border-t-primary-600 rounded-full animate-spin mb-1" />
                    <span className="text-[10px] font-semibold text-gray-700">
                      Đang nén {Math.round(item.progress)}%
                    </span>
                  </>
                )}
                {item.status === 'done' && (
                  <>
                    <CheckCircle2 className="h-5 w-5 text-green-600 mb-1" aria-hidden="true" />
                    <span className="text-[10px] font-bold text-green-700 bg-white/80 px-1.5 py-0.5 rounded">
                      {item.finalSize}
                    </span>
                  </>
                )}
                {item.status === 'error' && (
                  <>
                    <AlertCircle className="h-5 w-5 text-red-500 mb-1" aria-hidden="true" />
                    <span className="text-[10px] font-semibold text-red-600 leading-tight">{item.errorMsg}</span>
                  </>
                )}
              </div>

              <button
                type="button"
                onClick={() => removeImage(item.id, false)}
                className="absolute top-2 right-2 bg-black/50 text-white p-2 rounded-full z-10"
                aria-label={`Xoá ${item.file.name}`}
              >
                <X className="h-4 w-4" aria-hidden="true" />
              </button>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
