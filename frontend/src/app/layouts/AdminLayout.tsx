import { useState } from 'react';
import { Outlet } from 'react-router-dom';
import { Menu } from 'lucide-react';
import { AdminSidebar } from '@/shared/ui/AdminSidebar';
import { Sheet, SheetContent, SheetTitle, SheetTrigger } from '@/shared/ui/sheet';

export function AdminLayout() {
  const [isNavOpen, setIsNavOpen] = useState(false);

  return (
    <div className="flex h-screen overflow-hidden bg-slate-50">
      {/* Sidebar cố định chỉ từ lg trở lên */}
      <div className="hidden lg:flex h-full">
        <AdminSidebar />
      </div>

      <div className="flex min-w-0 flex-1 flex-col">
        {/* Header mobile: mở sidebar dạng drawer, tránh sidebar 256px chiếm hết màn hình */}
        <header className="lg:hidden flex h-14 shrink-0 items-center gap-3 bg-slate-900 px-4 text-white">
          <Sheet open={isNavOpen} onOpenChange={setIsNavOpen}>
            <SheetTrigger asChild>
              <button
                type="button"
                className="flex h-10 w-10 items-center justify-center rounded-lg hover:bg-white/10 cursor-pointer"
                aria-label="Mở menu quản trị"
              >
                <Menu className="h-5 w-5" aria-hidden="true" />
              </button>
            </SheetTrigger>
            <SheetContent
              side="left"
              className="w-72 max-w-[80vw] p-0 bg-slate-900 border-slate-800"
              aria-describedby={undefined}
            >
              <SheetTitle className="sr-only">Điều hướng quản trị</SheetTitle>
              <AdminSidebar onNavigate={() => setIsNavOpen(false)} />
            </SheetContent>
          </Sheet>
          <span className="text-sm font-bold tracking-tight">
            Admin<span className="text-blue-500">Panel</span>
          </span>
        </header>

        <main className="flex-1 overflow-y-auto p-4 lg:p-8">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
