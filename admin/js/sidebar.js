document.write(`
<aside class="w-[200px] h-full bg-[#304156] flex flex-col flex-shrink-0 z-20 shadow-xl relative transition-all duration-300">
    <div class="h-[50px] flex items-center justify-center bg-[#2b2f3a] text-white text-[16px] font-bold overflow-hidden cursor-pointer">
        <i class="fas fa-layer-group text-[#409eff] mr-2 text-xl"></i>
        <span class="tracking-wider">IIQE 管理系统</span>
    </div>
    <div class="flex-1 overflow-y-auto py-3">
        <ul class="text-[14px]" id="sidebar-menu">
            <li class="mb-1">
                <a href="index_admin.html" class="flex items-center px-5 py-[14px] text-[#bfcbd9] hover:bg-[#263445] hover:text-[#409eff] transition-colors border-l-4 border-transparent">
                    <i class="fas fa-desktop w-6 text-center text-[16px]"></i><span>首页</span>
                </a>
            </li>
            <li class="mb-1">
                <a href="user_admin.html" class="flex items-center px-5 py-[14px] text-[#bfcbd9] hover:bg-[#263445] hover:text-[#409eff] transition-colors border-l-4 border-transparent">
                    <i class="fas fa-users w-6 text-center text-[16px]"></i><span>用户管理</span>
                </a>
            </li>
            <li class="mb-1">
                <a href="question_admin.html" class="flex items-center px-5 py-[14px] text-[#bfcbd9] hover:bg-[#263445] hover:text-[#409eff] transition-colors border-l-4 border-transparent">
                    <i class="fas fa-book w-6 text-center text-[16px]"></i><span>题库管理</span>
                </a>
            </li>
            <li class="mb-1">
                <a href="course_admin.html" class="flex items-center px-5 py-[14px] text-[#bfcbd9] hover:bg-[#263445] hover:text-[#409eff] transition-colors border-l-4 border-transparent">
                    <i class="fas fa-bookmark w-6 text-center text-[16px]"></i><span>科目与章节</span>
                </a>
            </li>
            <li class="mb-1">
                <a href="activity_admin.html" class="flex items-center px-5 py-[14px] text-[#bfcbd9] hover:bg-[#263445] hover:text-[#409eff] transition-colors border-l-4 border-transparent">
                    <i class="fas fa-bullhorn w-6 text-center text-[16px]"></i><span>活动推广</span>
                </a>
            </li>
        </ul>
    </div>
</aside>
`);

// Execute after DOM loads to set active class
document.addEventListener("DOMContentLoaded", function() {
    // Determine current path
    const currentPath = window.location.pathname.split('/').pop() || 'index_admin.html';
    
    // Find all links in the sidebar
    const links = document.querySelectorAll('#sidebar-menu a');
    links.forEach(link => {
        const href = link.getAttribute('href');
        // If it matches the current path, set it to the active state
        if(currentPath === href) {
            link.classList.remove('text-[#bfcbd9]', 'border-transparent', 'hover:bg-[#263445]', 'hover:text-[#409eff]');
            link.classList.add('bg-[#263445]', 'text-[#409eff]', 'border-[#409eff]');
        }
    });
});
